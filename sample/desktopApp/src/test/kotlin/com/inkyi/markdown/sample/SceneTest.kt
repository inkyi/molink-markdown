package com.inkyi.markdown.sample

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class SceneTest {
    @Test
    fun renderSampleOffscreen() {
        val scene = ImageComposeScene(920, 680) { App() }
        try {
            scene.render().close()
            repeat(10) {
                Thread.sleep(60)
                scene.render().close()
            }
            val file = File("build/reports/sample.png")
            file.parentFile.mkdirs()
            scene.render().use { image ->
                image.encodeToData()!!.use { file.writeBytes(it.bytes) }
            }
            assertTrue(file.length() > 5000)
        } finally {
            scene.close()
        }
    }
}
