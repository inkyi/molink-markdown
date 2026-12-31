package com.inkyi.markdown.bench

import com.sun.management.ThreadMXBean
import java.lang.management.ManagementFactory

fun report(label: String, nanos: List<Long>) {
    val sorted = nanos.drop(warmup).sorted()
    check(sorted.size == samples)
    fun rank(p: Int) = sorted[(p * samples + 99) / 100 - 1] / 1000.0
    println("PERF $label n=$samples p50_us=${rank(50)} p95_us=${rank(95)} max_us=${rank(100)}")
}

fun measure(label: String, block: () -> Unit) {
    val stats = ManagementFactory.getThreadMXBean() as? ThreadMXBean
    val thread = Thread.currentThread().threadId()
    val allocations = mutableListOf<Long>()
    fun allocated() = if (stats?.isThreadAllocatedMemoryEnabled == true) stats.getThreadAllocatedBytes(thread) else -1L
    report(label, List(warmup + samples) {
        val before = allocated()
        val elapsed = kotlin.system.measureNanoTime(block)
        if (before >= 0) allocations += allocated() - before
        elapsed
    })
    if (allocations.isNotEmpty()) println("ALLOC $label median_bytes=" + allocations.drop(warmup).sorted()[samples / 2])
}
