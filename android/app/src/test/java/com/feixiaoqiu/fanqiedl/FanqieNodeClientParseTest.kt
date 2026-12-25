package com.feixiaoqiu.fanqiedl

import com.feixiaoqiu.fanqiedl.data.ChapterRef
import com.feixiaoqiu.fanqiedl.data.FanqieNodeClient
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FanqieNodeClientParseTest {

    private val id = "7143038691944959011"
    private val longText = "这是一段足够长的正文内容，用于通过长度校验。".repeat(3)

    @Test
    fun `解析搜索标签页里的书籍`() {
        val root = JSONObject(
            """
            {
              "search_tabs": [
                {
                  "title": "书籍",
                  "tab_type": 3,
                  "data": [
                    {
                      "book_id": "$id",
                      "book_name": "测试书名",
                      "author": "某作者",
                      "category": "悬疑",
                      "score": "9.0",
                      "abstract": "简介",
                      "thumb_url": "https://p3-novel.byteimg.com/img/novel-pic/abc~tplv-tt-cs0:120:160.image"
                    }
                  ]
                }
              ]
            }
            """.trimIndent()
        )
        val books = FanqieNodeClient.parseSearch(root)
        assertEquals(1, books.size)
        val b = books[0]
        assertEquals(id, b.bookId)
        assertEquals("测试书名", b.title)
        assertEquals("某作者", b.author)
        assertEquals("某作者 · 悬疑 · 9.0", b.meta)
        assertEquals("简介", b.description)
    }

    @Test
    fun `book_data 嵌套结构与重复书号会被合并去重`() {
        val root = JSONObject(
            """
            {
              "search_tabs": [
                {
                  "title": "书籍",
                  "tab_type": 3,
                  "data": [
                    { "book_id": "$id", "book_data": [
                        { "book_name": "第一本", "author": "甲" },
                        { "book_name": "重复本", "author": "乙" }
                    ] }
                  ]
                }
              ]
            }
            """.trimIndent()
        )
        val books = FanqieNodeClient.parseSearch(root)
        // book_data 内两条都没有 book_id，会继承外层 book_id，去重后只剩一条
        assertEquals(1, books.size)
        assertEquals("第一本", books[0].title)
    }

    @Test
    fun `非书籍 ID 与无标题条目被忽略`() {
        val root = JSONObject(
            """
            {
              "data": [
                { "book_id": "123", "book_name": "短ID" },
                { "book_id": "$id", "author": "" }
              ]
            }
            """.trimIndent()
        )
        assertTrue(FanqieNodeClient.parseSearch(root).isEmpty())
    }

    @Test
    fun `解析目录 item_data_list`() {
        val root = JSONObject(
            """
            {
              "data": {
                "item_data_list": [
                  { "item_id": "item-1", "title": "第1章" },
                  { "item_id": "item-2", "title": "第2章" },
                  { "title": "缺ID" }
                ]
              }
            }
            """.trimIndent()
        )
        val list = FanqieNodeClient.extractCatalog(root)
        assertEquals(3, list.size)
    }

    @Test
    fun `解析正文与标题`() {
        val root = JSONObject(
            JSONObject().put(
                "code",
                0,
            ).put(
                "data",
                JSONObject().put("content", longText).put("title", "第一章"),
            ).toString()
        )
        val got = FanqieNodeClient.extractContentRaw(root, "item-1")
        assertNotNull(got)
        assertEquals("第一章", got!!.second)
        assertTrue(got.first.startsWith("这是一段"))
    }

    @Test
    fun `data 以 itemId 为键时也能解析`() {
        val root = JSONObject(
            JSONObject().put(
                "data",
                JSONObject().put(
                    "item-1",
                    JSONObject().put("content", longText).put("chapter_title", "标题"),
                ),
            ).toString()
        )
        val got = FanqieNodeClient.extractContentRaw(root, "item-1")
        assertNotNull(got)
        assertEquals("标题", got!!.second)
    }

    @Test
    fun `错误码与过短正文返回 null`() {
        assertNull(
            FanqieNodeClient.extractContentRaw(
                JSONObject().put("code", 1).put("data", JSONObject().put("content", longText)),
                "item-1",
            )
        )
        assertNull(
            FanqieNodeClient.extractContentRaw(
                JSONObject().put("code", 0).put("data", JSONObject().put("content", "太短")),
                "item-1",
            )
        )
    }

    @Test
    fun `章节切片按起止章号取区间`() {
        val all = (1..5).map { ChapterRef("item-$it", "第${it}章", it - 1) }
        val got = FanqieNodeClient.sliceChapters(all, 2, 3)
        assertEquals(listOf("item-2", "item-3"), got.map { it.itemId })

        // 结束章超出总数时按总数截断
        assertEquals(5, FanqieNodeClient.sliceChapters(all, 0, 99).size)
        // 起止颠倒 / 起始越界返回空
        assertTrue(FanqieNodeClient.sliceChapters(all, 4, 2).isEmpty())
        assertTrue(FanqieNodeClient.sliceChapters(all, 99, 0).isEmpty())
    }

    @Test
    fun `封面地址规范化`() {
        val raw = "https://p6-novel.bytecdn.cn/novel-pic/abc123~tplv-tt-cs0:300:400.image?foo=1"
        assertEquals(
            "https://p3-novel.byteimg.com/img/novel-pic/abc123~tplv-tt-cs0:120:160.image",
            FanqieNodeClient.normalizeCover(raw),
        )
        assertEquals("https://example.com/a.jpg", FanqieNodeClient.normalizeCover("https://example.com/a.jpg"))
        assertEquals("", FanqieNodeClient.normalizeCover("   "))
    }

    @Test
    fun `文件名清洗掉非法字符并兜底`() {
        assertEquals("a_b_c_", FanqieNodeClient.safeFileName("a/b:c*"))
        assertEquals("novel", FanqieNodeClient.safeFileName("   "))
        assertEquals(80, FanqieNodeClient.safeFileName("字".repeat(120)).length)
    }
}
