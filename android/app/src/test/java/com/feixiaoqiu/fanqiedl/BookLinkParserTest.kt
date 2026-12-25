package com.feixiaoqiu.fanqiedl

import com.feixiaoqiu.fanqiedl.data.BookLinkParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookLinkParserTest {

    private val id = "7143038691944959011"

    @Test
    fun `解析番茄页面链接`() {
        assertEquals(id, BookLinkParser.parse("https://fanqienovel.com/page/$id"))
        assertEquals(id, BookLinkParser.parse("https://fanqienovel.com/page/$id?enter_from=search"))
    }

    @Test
    fun `解析分享链接里的 book_id`() {
        assertEquals(
            id,
            BookLinkParser.parse("https://changdunovel.com/wap/share-v2.html?book_id=$id&type=0"),
        )
    }

    @Test
    fun `纯数字 ID 直接识别`() {
        assertEquals(id, BookLinkParser.parse(id))
        assertEquals(id, BookLinkParser.parse("  $id  "))
    }

    @Test
    fun `整段分享文案里也能抠出链接`() {
        assertEquals(
            id,
            BookLinkParser.parse("快来看这本小说 https://fanqienovel.com/page/$id 超好看"),
        )
    }

    @Test
    fun `普通关键词与空文本返回 null`() {
        assertNull(BookLinkParser.parse("抽象职校生存手册"))
        assertNull(BookLinkParser.parse("12345"))
        assertNull(BookLinkParser.parse(""))
        assertNull(BookLinkParser.parse(null))
    }
}
