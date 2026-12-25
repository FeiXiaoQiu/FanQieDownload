package com.feixiaoqiu.fanqiedl.data

data class NodeConfig(
    val id: String,
    val name: String = "",
    val baseUrl: String,
    val enabled: Boolean = true,
    val builtin: Boolean = false,
)

data class SearchPage(
    val books: List<BookSummary>,
    val nextOffset: Int,
    val hasMore: Boolean,
)

/** 主界面背景 */
enum class BackgroundMode {
    DEFAULT,
    R18,
    CUSTOM_API,
    CUSTOM_IMAGE,
    ;

    companion object {
        fun fromStorage(raw: String?): BackgroundMode {
            return entries.find { it.name == raw } ?: DEFAULT
        }
    }
}

enum class BackgroundScale(val label: String) {
    FIT("完整显示"),
    CROP("铺满屏幕"),
    ;

    companion object {
        fun fromStorage(raw: String?): BackgroundScale {
            return entries.find { it.name == raw } ?: FIT
        }
    }
}

data class CustomBackground(
    val id: String,
    val name: String = "",
    val url: String = "",
)

data class BookSummary(
    val bookId: String,
    val title: String,
    val author: String = "",
    val coverUrl: String = "",
    val description: String = "",
    val meta: String = "",
)

data class BookInfo(
    val bookId: String,
    val title: String,
    val author: String,
    val abstract: String,
)

data class ChapterRef(
    val itemId: String,
    val title: String,
    val index: Int,
)

data class ChapterContent(
    val title: String,
    val text: String,
)

enum class ExportFormat(val label: String, val extension: String, val mimeType: String) {
    TXT("TXT", ".txt", "text/plain"),
    EPUB("EPUB", ".epub", "application/epub+zip"),
    ;

    companion object {
        fun fromName(raw: String?): ExportFormat = entries.find { it.name == raw } ?: TXT
    }
}

data class DownloadRequest(
    val bookId: String,
    val title: String,
    val startChapter: Int = 0,
    val endChapter: Int = 0,
    val resume: Boolean = true,
    val format: ExportFormat = ExportFormat.TXT,
    val concurrency: Int = 5,
    val retries: Int = 2,
    val coverUrl: String = "",
)

data class DownloadProgress(
    val current: Int,
    val total: Int,
    val message: String,
    val percent: Int,
)

data class DownloadResult(
    val status: String,
    val title: String,
    val filename: String,
    val displayPath: String,
    val uriString: String?,
    val done: Int,
    val total: Int,
    val errorCount: Int,
    val message: String,
)

class NoEnabledNodeException : Exception("请至少添加一个下载节点")

data class DownloadSource(
    val id: String,
    val name: String,
    val urlTemplate: String,
    val builtin: Boolean = false,
)
