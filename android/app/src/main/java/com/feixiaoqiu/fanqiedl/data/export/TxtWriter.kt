package com.feixiaoqiu.fanqiedl.data.export

import com.feixiaoqiu.fanqiedl.data.BookInfo
import com.feixiaoqiu.fanqiedl.data.ChapterContent
import java.io.OutputStream
import java.io.OutputStreamWriter

/**
 * TXT 导出。
 *
 * 流式写出：边遍历章节边写，不把整本书再拼成一个大 String。
 * 一部 3000 章的小说正文动辄十几 MB，一次性 join + toByteArray 会产生多份拷贝，
 * 低端机上很容易 OOM。
 */
object TxtWriter {

    fun write(
        out: OutputStream,
        meta: BookInfo,
        chapters: List<ChapterContent>,
        separator: String = "-".repeat(30),
    ) {
        val w = OutputStreamWriter(out, Charsets.UTF_8)
        w.write(buildHeader(meta, chapters.size))
        chapters.forEach { ch ->
            w.write(ch.title)
            w.write("\n\n")
            w.write(ch.text)
            w.write("\n\n")
            w.write(separator)
            w.write("\n\n")
        }
        w.flush()
        // 只 flush 不 close：OutputStream 的生命周期由调用方（Uri / FileOutputStream）掌管
    }

    private fun buildHeader(meta: BookInfo, count: Int): String = buildString {
        appendLine(meta.title)
        appendLine("作者：${meta.author}")
        appendLine("书籍ID：${meta.bookId}")
        appendLine("章节数：$count")
        appendLine("模式：Android 本地")
        if (meta.abstract.isNotBlank()) {
            appendLine("简介：${meta.abstract.take(500)}")
        }
        appendLine()
        appendLine("=".repeat(40))
        appendLine()
    }
}
