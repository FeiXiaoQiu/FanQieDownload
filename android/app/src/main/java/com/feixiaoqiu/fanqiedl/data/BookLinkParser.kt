package com.feixiaoqiu.fanqiedl.data

/**
 * 从文本 / 链接里解析番茄书籍 ID（参考书舟的剪贴板链接解析）。
 * 支持：
 *   https://fanqienovel.com/page/1234567890123
 *   https://changdunovel.com/wap/share-v2.html?book_id=1234567890123
 *   纯数字书籍 ID
 */
object BookLinkParser {

    private val PAGE_LINK = Regex("""fanqienovel\.com/(?:page|book|reader)/(\d{10,})""", RegexOption.IGNORE_CASE)
    private val CHANGDU_LINK = Regex("""changdunovel\.com/[^\s]*[?&]book_id=(\d{10,})""", RegexOption.IGNORE_CASE)
    private val ANY_BOOK_ID = Regex("""(?:book_id=|/page/|/book/)(\d{10,})""", RegexOption.IGNORE_CASE)
    private val PURE_ID = Regex("""^\s*(\d{10,})\s*$""")

    fun parse(text: String?): String? {
        if (text.isNullOrBlank()) return null
        PAGE_LINK.find(text)?.let { return it.groupValues[1] }
        CHANGDU_LINK.find(text)?.let { return it.groupValues[1] }
        ANY_BOOK_ID.find(text)?.let { return it.groupValues[1] }
        PURE_ID.find(text)?.let { return it.groupValues[1] }
        return null
    }
}
