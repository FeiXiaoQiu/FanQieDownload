package com.feixiaoqiu.fanqiedl.export

import com.feixiaoqiu.fanqiedl.data.BookInfo
import com.feixiaoqiu.fanqiedl.data.ChapterContent
import com.feixiaoqiu.fanqiedl.data.export.TxtWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class TxtWriterTest {

    private val meta = BookInfo(
        bookId = "7143038691944959011",
        title = "测试书",
        author = "某作者",
        abstract = "这是简介",
    )

    private val chapters = listOf(
        ChapterContent("第1章", "正文一"),
        ChapterContent("第2章", "正文二"),
    )

    @Test
    fun `输出包含书籍头信息与章节内容且顺序正确`() {
        val out = ByteArrayOutputStream()
        TxtWriter.write(out, meta, chapters)
        val text = out.toString("UTF-8")

        assertTrue(text.startsWith("测试书\n作者：某作者\n书籍ID：7143038691944959011\n章节数：2\n"))
        assertTrue(text.contains("简介：这是简介"))
        val i1 = text.indexOf("第1章\n\n正文一")
        val i2 = text.indexOf("第2章\n\n正文二")
        assertTrue(i1 > 0 && i2 > i1)
    }

    @Test
    fun `简介为空时不输出简介行`() {
        val out = ByteArrayOutputStream()
        TxtWriter.write(out, meta.copy(abstract = ""), chapters)
        val text = out.toString("UTF-8")
        assertTrue(!text.contains("简介："))
    }

    @Test
    fun `章节之间用分隔线隔开`() {
        val out = ByteArrayOutputStream()
        TxtWriter.write(out, meta, chapters, separator = "====")
        val text = out.toString("UTF-8")
        assertEquals(2, Regex("\n====\n").findAll(text).count())
    }
}
