package com.feixiaoqiu.fanqiedl.data

/**
 * 版本号解析与比较（纯逻辑，可单测）。
 * 不能直接用 String.compareTo —— "0.10.0" 在字符串比较下小于 "0.9.0"。
 */
object VersionLogic {

    fun normalize(raw: String): String {
        return raw.trim().removePrefix("v").removePrefix("V")
            .substringBefore("-")
            .substringBefore("+")
    }

    /** a > b => 1; equal => 0; a < b => -1 */
    fun compare(a: String, b: String): Int {
        val pa = normalize(a).split('.').map { it.toIntOrNull() ?: 0 }
        val pb = normalize(b).split('.').map { it.toIntOrNull() ?: 0 }
        val n = maxOf(pa.size, pb.size)
        for (i in 0 until n) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }
}
