package com.feixiaoqiu.fanqiedl.export

import com.feixiaoqiu.fanqiedl.data.export.EpubWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class EpubWriterTest {

    private fun write(
        chapters: List<Pair<String, String>> = listOf(
            "第一章 <开始>" to "正文第一段\n\n第二段 & 结尾",
            "第二章" to "第二章正文",
        ),
        cover: ByteArray? = null,
    ): Map<String, ByteArray> {
        val out = ByteArrayOutputStream()
        EpubWriter.write(
            out = out,
            title = "测试 & 书名",
            author = "作者<甲>",
            bookId = "7143038691944959011",
            chapters = chapters,
            cover = cover,
        )
        val entries = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zis ->
            while (true) {
                val e = zis.nextEntry ?: break
                entries[e.name] = zis.readBytes()
            }
        }
        return entries
    }

    private fun Map<String, ByteArray>.text(name: String) =
        (this[name] ?: error("缺少条目 $name")).toString(Charsets.UTF_8)

    @Test
    fun `mimetype 必须是第一个条目且不压缩`() {
        val out = ByteArrayOutputStream()
        EpubWriter.write(out, "书", "作者", "1", listOf("章" to "正文"))
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zis ->
            val first = zis.nextEntry
            assertEquals("mimetype", first.name)
            assertEquals(java.util.zip.ZipEntry.STORED, first.method)
            assertEquals("application/epub+zip", zis.readBytes().toString(Charsets.US_ASCII))
        }
    }

    @Test
    fun `包含必需条目与按顺序的章节文件`() {
        val entries = write()
        assertTrue(entries.containsKey("META-INF/container.xml"))
        assertTrue(entries.containsKey("OEBPS/content.opf"))
        assertTrue(entries.containsKey("OEBPS/nav.xhtml"))
        assertTrue(entries.containsKey("OEBPS/chap_1.xhtml"))
        assertTrue(entries.containsKey("OEBPS/chap_2.xhtml"))
    }

    @Test
    fun `XHTML 与 OPF 中的特殊字符会被转义`() {
        val entries = write()
        val opf = entries.text("OEBPS/content.opf")
        assertTrue(opf.contains("<dc:title>测试 &amp; 书名</dc:title>"))
        assertTrue(opf.contains("<dc:creator>作者&lt;甲&gt;</dc:creator>"))

        val ch1 = entries.text("OEBPS/chap_1.xhtml")
        assertTrue(ch1.contains("<title>第一章 &lt;开始&gt;</title>"))
        assertTrue(ch1.contains("<p>第二段 &amp; 结尾</p>"))
    }

    @Test
    fun `spine 顺序与目录一致`() {
        val opf = write().text("OEBPS/content.opf")
        val c1 = opf.indexOf("""<itemref idref="c1"/>""")
        val c2 = opf.indexOf("""<itemref idref="c2"/>""")
        assertTrue(c1 > 0 && c2 > c1)
    }

    @Test
    fun `nav 目录包含所有章节链接`() {
        val nav = write().text("OEBPS/nav.xhtml")
        assertTrue(nav.contains("""<a href="chap_1.xhtml">第一章 &lt;开始&gt;</a>"""))
        assertTrue(nav.contains("""<a href="chap_2.xhtml">第二章</a>"""))
    }

    @Test
    fun `传入合法封面时写入图片并标记 cover-image`() {
        // PNG 头 + 填充
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) +
            ByteArray(16) { 1 }
        val entries = write(cover = png)
        assertTrue(entries.containsKey("OEBPS/images/cover.png"))
        assertTrue(entries["OEBPS/images/cover.png"]!!.contentEquals(png))
        val opf = entries.text("OEBPS/content.opf")
        assertTrue(opf.contains("""href="images/cover.png""""))
        assertTrue(opf.contains("""properties="cover-image""""))
        assertTrue(opf.contains("""<meta name="cover" content="cover-img"/>"""))
    }

    @Test
    fun `封面数据不是图片时直接忽略`() {
        val entries = write(cover = "not an image".toByteArray())
        assertFalse(entries.keys.any { it.startsWith("OEBPS/images/") })
        val opf = entries.text("OEBPS/content.opf")
        assertFalse(opf.contains("cover-image"))
    }
}
