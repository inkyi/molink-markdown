package com.inkyi.markdown.bench

val sizes = listOf(102400, 1048576)
const val warmup = 5
const val samples = 31

fun corpus(size: Int): String {
    val unit = "## 示例\n\n写下 **重要** 观察与 `记录`，[资料](sample://ref)。\n\n"
    val bytes = unit.encodeToByteArray().size
    return (unit.repeat(size / bytes) + "x".repeat(size % bytes)).also { check(it.encodeToByteArray().size == size) }
}
