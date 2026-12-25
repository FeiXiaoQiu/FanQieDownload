package com.feixiaoqiu.fanqiedl.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.coroutineContext

class DownloadRepository(
    private val context: Context,
    private val client: FanqieNodeClient,
) {
    private val cacheDir: File
        get() = File(context.filesDir, "chapter_cache").also { it.mkdirs() }

    fun download(req: DownloadRequest): Flow<Any> = flow {
        emit(DownloadProgress(0, 0, "获取书籍信息…", 2))
        val meta = try {
            client.info(req.bookId)
        } catch (_: Exception) {
            BookInfo(req.bookId, req.title.ifBlank { "小说${req.bookId}" }, "未知", "")
        }
        coroutineContext.ensureActive()

        emit(DownloadProgress(0, 0, "获取目录…", 5))
        val all = client.catalog(req.bookId)
        if (all.isEmpty()) throw IllegalStateException("目录为空，节点可能不可用")
        if (req.startChapter > all.size) {
            throw IllegalStateException("起始章 ${req.startChapter} 超出总章节数 ${all.size}")
        }
        if (req.endChapter in 1 until req.startChapter) {
            throw IllegalStateException("结束章不能小于起始章")
        }
        val chapters = FanqieNodeClient.sliceChapters(all, req.startChapter, req.endChapter)
        if (chapters.isEmpty()) throw IllegalStateException("章节列表为空")

        val total = chapters.size
        val results = arrayOfNulls<Pair<String, String>>(total)
        var done = 0
        var cached = 0
        var errors = 0
        var consecutiveFail = 0
        var aborted: String? = null

        for ((idx, ch) in chapters.withIndex()) {
            coroutineContext.ensureActive()
            var title = ch.title.ifBlank { "第${idx + 1}章" }
            try {
                if (req.resume) {
                    val c = loadCache(req.bookId, ch.itemId)
                    if (c != null) {
                        results[idx] = c.first to c.second
                        cached++
                        consecutiveFail = 0
                        done++
                        emit(
                            DownloadProgress(
                                done, total,
                                "下载中 $done/$total（缓存 $cached）",
                                5 + (done * 90 / total)
                            )
                        )
                        continue
                    }
                }
                val got = client.content(ch.itemId)
                if (got.title.isNotBlank()) title = got.title
                results[idx] = title to got.text
                if (req.resume) saveCache(req.bookId, ch.itemId, title, got.text)
                consecutiveFail = 0
            } catch (e: Exception) {
                if (!coroutineContext.isActive) throw e
                results[idx] = title to "【本章获取失败：${e.message ?: "未知错误"}】"
                errors++
                consecutiveFail++
                if (consecutiveFail >= 10) {
                    aborted = "连续 $consecutiveFail 章获取失败"
                }
            }
            done++
            emit(
                DownloadProgress(
                    done, total,
                    "下载中 $done/$total" + if (cached > 0) "（缓存 $cached）" else "",
                    5 + (done * 90 / total)
                )
            )
            // 节点整体不可用时提前收尾，但已下载的章节照常写盘，不白等
            if (aborted != null) break
        }

        coroutineContext.ensureActive()
        emit(DownloadProgress(total, total, "写入文件…", 96))

        val builder = StringBuilder()
        builder.append(meta.title).append('\n')
        builder.append("作者：").append(meta.author).append('\n')
        builder.append("书籍ID：").append(req.bookId).append('\n')
        builder.append("章节数：").append(total).append('\n')
        builder.append("模式：Android 本地").append('\n')
        if (meta.abstract.isNotBlank()) {
            builder.append("简介：").append(meta.abstract.take(500)).append('\n')
        }
        builder.append('\n').append("=".repeat(40)).append("\n\n")
        results.forEach { item ->
            if (item != null) {
                builder.append(item.first).append("\n\n")
                builder.append(item.second).append("\n\n")
                builder.append("-".repeat(30)).append("\n\n")
            }
        }

        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val filename = FanqieNodeClient.safeFileName(meta.title) + "-${req.bookId}-$stamp.txt"
        val saved = writeToDownloads(filename, builder.toString())

        emit(
            DownloadResult(
                status = if (aborted != null) "partial" else "done",
                title = meta.title,
                filename = filename,
                displayPath = saved.displayPath,
                uriString = saved.uri?.toString(),
                done = done,
                total = total,
                errorCount = errors,
                message = buildString {
                    append(if (aborted != null) "已中止" else "下载完成")
                    if (cached > 0) append("（缓存 $cached 章）")
                    if (errors > 0) append("，失败 $errors 章")
                    if (aborted != null) append("：$aborted，已完成 $done/$total")
                },
            )
        )

        // 整本下载成功后缓存已无意义，避免 filesDir 无限增长
        if (aborted == null) clearChapterCache(req.bookId)
    }.flowOn(Dispatchers.IO)

    private fun loadCache(bookId: String, itemId: String): Pair<String, String>? {
        val f = File(cacheDir, "${bookId}_$itemId.json")
        if (!f.isFile) return null
        return try {
            val o = JSONObject(f.readText())
            val text = o.optString("text")
            if (text.length > 20) o.optString("title") to text else null
        } catch (_: Exception) {
            null
        }
    }

    private fun saveCache(bookId: String, itemId: String, title: String, text: String) {
        try {
            val f = File(cacheDir, "${bookId}_$itemId.json")
            f.writeText(
                JSONObject()
                    .put("title", title)
                    .put("text", text)
                    .put("t", System.currentTimeMillis())
                    .toString()
            )
        } catch (_: Exception) {
            /* quota */
        }
    }

    private fun clearChapterCache(bookId: String) {
        try {
            cacheDir.listFiles { f -> f.name.startsWith("${bookId}_") }?.forEach { it.delete() }
        } catch (_: Exception) {
            /* ignore */
        }
    }

    data class SavedFile(val displayPath: String, val uri: Uri?)

    private fun writeToDownloads(filename: String, content: String): SavedFile {
        val bytes = content.toByteArray(Charsets.UTF_8)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, filename)
                put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                put(MediaStore.Downloads.IS_PENDING, 1)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/FanQieDownload")
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("无法创建下载文件")
            try {
                resolver.openOutputStream(uri)?.use { it.write(bytes) }
                    ?: throw IllegalStateException("无法写入下载文件")
                val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
                return SavedFile("Download/FanQieDownload/$filename", uri)
            } catch (e: Exception) {
                // 失败时删掉 pending 记录，别在"下载"目录留半截文件
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        }

        @Suppress("DEPRECATION")
        val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val outDir = File(dir, "FanQieDownload").also { it.mkdirs() }
        val file = File(outDir, filename)
        FileOutputStream(file).use { it.write(bytes) }
        return SavedFile(file.absolutePath, Uri.fromFile(file))
    }
}
