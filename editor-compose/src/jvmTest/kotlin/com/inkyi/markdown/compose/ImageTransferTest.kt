package com.inkyi.markdown.compose

import java.awt.datatransfer.*
import java.awt.image.BufferedImage
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class ImageTransferTest {
    @Test fun privateClipboardDecodesPlainStreamOnly() {
        val clipboard = Clipboard("test")
        val value = "中文🌱\r\nabc"
        clipboard.setContents(StringSelection(value), null)
        assertEquals(value, clipboard.getContents(null).plainText())
        fun stream(mime: String) = object : Transferable {
            val type = DataFlavor("$mime; charset=UTF-16LE; class=java.io.InputStream")
            override fun getTransferDataFlavors() = arrayOf(type)
            override fun isDataFlavorSupported(flavor: DataFlavor) = flavor == type
            override fun getTransferData(flavor: DataFlavor) = value.byteInputStream(Charsets.UTF_16LE)
        }
        clipboard.setContents(stream("text/plain"), null)
        assertEquals(value, clipboard.getContents(null).plainText())
        assertNull(stream("text/html").plainText())
        assertEquals(PasteContent(null, value), stream("text/html").richText())
        assertEquals(PasteContent(value, null), StringSelection(value).richText())
    }

    @Test fun nativeImageAndText() = runTest {
        assertNull(StringSelection("文字").images())
        val data = object : Transferable {
            override fun getTransferDataFlavors() = arrayOf(DataFlavor.imageFlavor)
            override fun isDataFlavorSupported(flavor: DataFlavor) = flavor == DataFlavor.imageFlavor
            override fun getTransferData(flavor: DataFlavor) = BufferedImage(40, 16, BufferedImage.TYPE_INT_RGB)
        }
        val bitmap = assertNotNull(data.images()).invoke(EditorLimits()).single()
        assertEquals(40, bitmap.width)
        assertEquals(16, bitmap.height)
        assertFails { ImagePixelBudget().reserve(65536, 65536) }
        assertFails { assertNotNull(data.images()).invoke(EditorLimits(maxTotalPixels = 639)) }
    }
}
