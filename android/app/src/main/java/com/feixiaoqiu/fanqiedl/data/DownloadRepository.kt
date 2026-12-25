package com.feixiaoqiu.fanqiedl.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.feixiaoqiu.fanqiedl.data.export.EpubWriter
import com.feixiaoqiu.fanqiedl.data.export.TxtWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

class DownloadRepository(
    private val context: Context,
    private val client: FanqieNodeClient,
    private val history: DownloadHistoryStore? = null,
) {
    private val cacheDir: File
        get() = File(context.filesDir, "chapter_cache").also { it.mkdirs() }

    private val http: OkHttpClient = OkHttpClient.Builder()
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    fun download(req: DownloadRequest): Flow<Any> = channelFlow {
        send(DownloadProgress(0, 0, "获取书籍信息…", 2))
        val meta = try {
            client.info(req.bookId)
        } catch (_: Exception) {
            BookInfo(req.bookId, req.title.ifBlank { "小说${req.bookId}" }, "未知", "")
        }
        coroutineContext.ensureActive()

        send(DownloadProgress(0, 0, "获取目录…", 5))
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
        val engine = DownloadEngine(
            fetch = { ch, idx ->
                val got = client.content(ch.itemId)
                ChapterContent(
                    title = got.title.ifBlank { ch.title.ifBlank { "第${idx + 1}章" } },
                    text = got.text,
                )
            },
            loadCache = { ch -> loadCache(req.bookId, ch.itemId) },
            saveCache = { ch, content -> saveCache(req.bookId, ch.itemId, content.title, content.text) },
            concurrency = req.concurrency.coerceIn(1, 16),
            retries = req.retries.coerceIn(0, 5),
        )
        val outcome = engine.run(chapters, resume = req.resume) { done, totalCount, cached ->
            val suffix = if (cached > 0) "（缓存 $cached）" else ""
            trySend(
                DownloadProgress(
                    done,
                    totalCount,
                    "下载中 $done/$totalCount$suffix",
                    5 + (done * 90 / totalCount),
                )
            )
        }

        coroutineContext.ensureActive()
        send(DownloadProgress(outcome.chapters.size, total, "写入文件…", 96))

        val format = req.format
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val filename = FanqieNodeClient.safeFileName(meta.title) + "-${req.bookId}-$stamp" + format.extension
        val saved = writeToDownloads(filename, format.mimeType) { out ->
            when (format) {
                ExportFormat.TXT -> TxtWriter.write(out, meta, outcome.chapters)
                ExportFormat.EPUB -> EpubWriter.write(
                    out,
                    title = meta.title,
                    author = meta.author,
                    bookId = req.bookId,
                    chapters = outcome.chapters.map { it.title to it.text },
                    cover = if (req.coverUrl.isNotBlank()) fetchCover(req.coverUrl) else null,
                )
            }
        }

        val result = DownloadResult(
            status = if (outcome.abortedReason != null) "partial" else "done",
            title = meta.title,
            filename = filename,
            displayPath = saved.displayPath,
            uriString = saved.uri?.toString(),
            done = outcome.chapters.size,
            total = total,
            errorCount = outcome.errorCount,
            message = buildString {
                append(if (outcome.abortedReason != null) "已中止" else "下载完成")
                if (outcome.cachedCount > 0) append("（缓存 ${outcome.cachedCount} 章）")
                if (outcome.errorCount > 0) append("，失败 ${outcome.errorCount} 章")
                if (outcome.abortedReason != null) {
                    append("：${outcome.abortedReason}，已完成 ${outcome.chapters.size}/$total")
                }
            },
        )
        // 记入下载历史（前台 / 后台都走这里）
        runCatching { history?.record(req.bookId, format, result) }
        send(result)

        // 整本下载成功后缓存已无意义，避免 filesDir 无限增长
        if (outcome.abortedReason == null) clearChapterCache(req.bookId)
    }.flowOn(Dispatchers.IO)

    /** 拉取封面图；失败或过大都直接放弃，不影响正文导出 */
    private fun fetchCover(url: String): ByteArray? {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Guanyu-Android")
                .get()
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val bytes = resp.body?.bytes() ?: return null
                if (bytes.isEmpty() || bytes.size > 4 * 1024 * 1024) null else bytes
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun loadCache(bookId: String, itemId: String): ChapterContent? {
        val f = File(cacheDir, "${bookId}_$itemId.json")
        if (!f.isFile) return null
        return try {
            val o = JSONObject(f.readText())
            val text = o.optString("text")
            if (text.length > 20) ChapterContent(o.optString("title"), text) else null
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

    private fun writeToDownloads(
        filename: String,
        mime: String,
        write: (OutputStream) -> Unit,
    ): SavedFile {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, filename)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.IS_PENDING, 1)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/FanQieDownload")
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("无法创建下载文件")
            try {
                resolver.openOutputStream(uri)?.use { write(it) }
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
        FileOutputStream(file).use { write(it) }
        return SavedFile(file.absolutePath, Uri.fromFile(file))
    }
}
