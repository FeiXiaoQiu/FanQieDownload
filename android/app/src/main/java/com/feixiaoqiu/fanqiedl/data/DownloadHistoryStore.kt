package com.feixiaoqiu.fanqiedl.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * 下载历史存储（JSON 文件）。
 * 最多保留 [MAX_ENTRIES] 条，新的在最前。
 */
class DownloadHistoryStore(context: Context) {
    private val file = File(context.applicationContext.filesDir, FILE_NAME)
    private val lock = Mutex()

    private val _entries = MutableStateFlow(load())
    val entries: StateFlow<List<DownloadHistoryEntry>> = _entries.asStateFlow()

    private fun load(): List<DownloadHistoryEntry> {
        return try {
            if (!file.isFile) emptyList() else DownloadHistoryCodec.parse(file.readText())
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun add(entry: DownloadHistoryEntry) = lock.withLock {
        val next = (listOf(entry) + _entries.value).take(MAX_ENTRIES)
        _entries.value = next
        persist(next)
    }

    /** 由下载结果生成一条记录并落盘 */
    suspend fun record(bookId: String, format: ExportFormat, result: DownloadResult) {
        add(
            DownloadHistoryEntry(
                id = "h-" + UUID.randomUUID().toString().take(8),
                bookId = bookId,
                title = result.title,
                filename = result.filename,
                displayPath = result.displayPath,
                format = format,
                status = result.status,
                done = result.done,
                total = result.total,
                errorCount = result.errorCount,
                message = result.message,
                timestamp = System.currentTimeMillis(),
            )
        )
    }

    suspend fun remove(id: String) = lock.withLock {
        val next = _entries.value.filterNot { it.id == id }
        _entries.value = next
        persist(next)
    }

    suspend fun clear() = lock.withLock {
        _entries.value = emptyList()
        persist(emptyList())
    }

    private suspend fun persist(list: List<DownloadHistoryEntry>) {
        withContext(Dispatchers.IO) {
            runCatching { file.writeText(DownloadHistoryCodec.serialize(list)) }
        }
    }

    companion object {
        const val MAX_ENTRIES = 100
        private const val FILE_NAME = "download_history.json"
    }
}
