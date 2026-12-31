package com.inkyi.markdown.sample

import android.app.ActivityManager
import android.app.Instrumentation
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Debug
import androidx.activity.compose.setContent
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.inkyi.markdown.compose.*
import com.inkyi.markdown.parser.MarkdownResource
import java.io.ByteArrayOutputStream
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.runBlocking

/** 仅在专用设备上用合成图片测量解码、宿主持有和切换后的进程内存。 */
internal fun Instrumentation.imageMemory(activity: MainActivity): String {
    val manager = activity.getSystemService(ActivityManager::class.java)
    val memory = ActivityManager.MemoryInfo().also { manager.getMemoryInfo(it) }
    val report = StringBuilder("ramMiB=${memory.totalMem / 1048576} lowRam=${manager.isLowRamDevice} heapMiB=${manager.memoryClass}\n")
    val references = mutableListOf<WeakReference<Bitmap>>()
    fun sample(name: String) {
        val info = Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }
        val runtime = Runtime.getRuntime()
        report.appendLine("$name live=${references.count { it.get() != null }} pssKiB=${info.totalPss} nativeKiB=${Debug.getNativeHeapAllocatedSize() / 1024} javaKiB=${(runtime.totalMemory() - runtime.freeMemory()) / 1024}")
    }
    fun main(action: () -> Unit) {
        var failure: Throwable? = null
        runOnMainSync { failure = runCatching(action).exceptionOrNull() }
        failure?.let { throw it }
    }

    val editor = mutableStateOf(MarkdownEditorState("start", "正文"))
    val images = mutableMapOf<String, ImageBitmap>()
    val mounted = AtomicReference<String>()
    val loads = AtomicInteger()
    val host = object : MarkdownResourceHost {
        override suspend fun loadImage(resource: MarkdownResource): ImageBitmap? =
            images[resource.uri]?.also { loads.incrementAndGet() }
        override fun open(resource: MarkdownResource) = Unit
    }
    main {
        activity.setContent {
            val current = editor.value
            MarkdownEditor(current, mode = MarkdownEditorMode.LIVE_PREVIEW, resourceHost = host)
            SideEffect { mounted.set(current.snapshot.documentId) }
        }
    }
    val bitmap = Bitmap.createBitmap(1536, 1024, Bitmap.Config.ARGB_8888)
    bitmap.eraseColor(android.graphics.Color.BLUE)
    val png = ByteArrayOutputStream().use {
        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        it.toByteArray()
    }
    bitmap.recycle()
    Thread.sleep(1500)
    sample("start")
    repeat(3) { round ->
        val before = loads.get()
        val batch = List(4) { index ->
            val ref = MarkdownResource("图$index", "demo://image/$round/$index", true)
            val decoded = checkNotNull(BitmapFactory.decodeByteArray(png, 0, png.size))
            references += WeakReference(decoded)
            main { images[ref.uri] = decoded.asImageBitmap() }
            sample("decode-$round-$index")
            ref
        }
        main {
            val state = editor.value
            runBlocking { check(state.importResources { batch } == ImportResult.INSERTED) }
            check(batch.all { it.uri in state.markdown })
        }
        Thread.sleep(1800)
        check(loads.get() > before) { "图片未进入预览" }
        sample("preview-$round")
        main { editor.value = MarkdownEditorState("next$round", "正文") }
        // 消息队列空闲时，Compose 仍可能在等待下一帧。等新文档实际挂载后才释放宿主引用。
        val deadline = android.os.SystemClock.elapsedRealtime() + 5000
        while (mounted.get() != "next$round") {
            check(android.os.SystemClock.elapsedRealtime() < deadline) { "文档切换超时" }
            Thread.sleep(30)
        }
        main { images.clear() }
        sample("switch-$round")
        repeat(2) {
            Runtime.getRuntime().gc()
            Thread.sleep(450)
        }
        sample("settled-$round")
    }
    return report.append("PASS images loads=${loads.get()}").toString()
}
