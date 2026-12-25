package com.feixiaoqiu.fanqiedl.data

import org.json.JSONArray
import org.json.JSONObject

/** 一条下载记录（参考书舟的下载历史） */
data class DownloadHistoryEntry(
    val id: String,
    val bookId: String,
    val title: String,
    val filename: String,
    val displayPath: String,
    val format: ExportFormat,
    val status: String,
    val done: Int,
    val total: Int,
    val errorCount: Int,
    val message: String,
    val timestamp: Long,
)

/** 下载记录的 JSON 编解码（纯逻辑，可单测） */
object DownloadHistoryCodec {

    fun serialize(list: List<DownloadHistoryEntry>): String {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("bookId", e.bookId)
                    .put("title", e.title)
                    .put("filename", e.filename)
                    .put("displayPath", e.displayPath)
                    .put("format", e.format.name)
                    .put("status", e.status)
                    .put("done", e.done)
                    .put("total", e.total)
                    .put("errorCount", e.errorCount)
                    .put("message", e.message)
                    .put("timestamp", e.timestamp)
            )
        }
        return arr.toString()
    }

    fun parse(raw: String?): List<DownloadHistoryEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val title = o.optString("title")
                    if (title.isBlank()) continue
                    add(
                        DownloadHistoryEntry(
                            id = o.optString("id"),
                            bookId = o.optString("bookId"),
                            title = title,
                            filename = o.optString("filename"),
                            displayPath = o.optString("displayPath"),
                            format = ExportFormat.fromName(o.optString("format")),
                            status = o.optString("status", "done"),
                            done = o.optInt("done", 0),
                            total = o.optInt("total", 0),
                            errorCount = o.optInt("errorCount", 0),
                            message = o.optString("message"),
                            timestamp = o.optLong("timestamp", 0L),
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
