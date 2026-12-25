package com.feixiaoqiu.fanqiedl

import com.feixiaoqiu.fanqiedl.data.VersionLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionLogicTest {

    @Test
    fun `去掉 v 前缀与后缀`() {
        assertEquals("1.6.0", VersionLogic.normalize("v1.6.0"))
        assertEquals("2.0", VersionLogic.normalize("V2.0"))
        assertEquals("1.6.0", VersionLogic.normalize(" 1.6.0-beta "))
        assertEquals("1.6.0", VersionLogic.normalize("v1.6.0+build1"))
    }

    @Test
    fun `0_10 比 0_9 新`() {
        // 字符串比较会得出相反结论，这正是不能用 String.compareTo 的原因
        assertTrue(VersionLogic.compare("0.10.0", "0.9.0") > 0)
        assertTrue(VersionLogic.compare("0.9.0", "0.10.0") < 0)
    }

    @Test
    fun `缺位的段按 0 补齐`() {
        assertEquals(0, VersionLogic.compare("1.2", "1.2.0"))
        assertTrue(VersionLogic.compare("1.2.1", "1.2") > 0)
    }

    @Test
    fun `带 v 前缀也能正确比较`() {
        assertTrue(VersionLogic.compare("v1.6.0", "1.5.9") > 0)
        assertEquals(0, VersionLogic.compare("v1.6.0", "1.6.0"))
    }
}
