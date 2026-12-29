package com.inkyi.markdown.compose

import java.awt.datatransfer.*
import java.awt.image.BufferedImage
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class ImageTransferTest {
    @Test fun nativeImageAndText() = runTest {
        assertNull(StringSelection("文字").images())
        val data = object : Transferable {
            override fun getTransferDataFlavors() = arrayOf(DataFlavor.imageFlavor)
            override fun isDataFlavorSupported(flavor: DataFlavor) = flavor == DataFlavor.imageFlavor
            override fun getTransferData(flavor: DataFlavor) = BufferedImage(40, 16, BufferedImage.TYPE_INT_RGB)
        }
        val bitmap = assertNotNull(data.images()).invoke().single()
        assertEquals(40, bitmap.width)
        assertEquals(16, bitmap.height)
        assertFails { checkImageSize(65536, 65536) }
    }
}
