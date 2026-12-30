package com.inkyi.markdown.sample

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import com.inkyi.markdown.compose.*
import com.inkyi.markdown.parser.MarkdownResource
import com.inkyi.markdown.parser.MarkdownResourceImporter

/** 仅用于离线体验。实际接入时，导入器应等待文件保存成功再返回引用。 */
internal class SampleResources(
    private val language: () -> MarkdownLanguage,
    private val showMessage: (String) -> Unit,
    private val showCsv: (String) -> Unit,
) : MarkdownImageHost {
    private val images = mutableMapOf<String, ImageBitmap>()
    private val landscape by lazy { drawLandscape() }
    private val csv = "time,place,weather\n06:30,Forest,Cloudy\n07:15,Creek,Sunny"

    val options = MarkdownResourceOptions(
        imageImporter = MarkdownResourceImporter {
            val name = language().text("山间日出", "Sunrise")
            listOf(MarkdownResource(name, "demo://sunrise", image = true))
        },
        attachmentImporter = MarkdownResourceImporter {
            val name = language().text("观察表.csv", "observations.csv")
            listOf(MarkdownResource(name, "demo://sheet", image = false))
        },
        onImportResult = ::onImageImport,
    )

    override suspend fun loadImage(resource: MarkdownResource): ImageBitmap? =
        if (resource.uri == "demo://sunrise") landscape else images[resource.uri]

    override fun open(resource: MarkdownResource) {
        if (resource.uri == "demo://sheet") showCsv(csv)
        else showMessage(language().text("资源 · ", "Resource · ") + resource.label)
    }

    // 粘贴和拖放走独立的图片输入接口。
    override suspend fun storeImages(images: List<ImageBitmap>) = images.map {
        val id = this.images.size + 1
        val uri = "demo://image/$id"
        this.images[uri] = it
        MarkdownResource(language().text("图片 $id", "Image $id"), uri, image = true)
    }

    override fun onImageImport(result: ImportResult) {
        val ui = language()
        showMessage(when (result) {
            ImportResult.INSERTED -> ui.text("已插入 · 仅在内存中", "Inserted · In memory only")
            ImportResult.CANCELLED -> ui.text("已取消", "Cancelled")
            else -> ui.text("未插入 · $result", "Not inserted · $result")
        })
    }
}

// 用共享绘图 API 生成示例图片，运行示例无需联网或申请文件权限。
private fun drawLandscape(): ImageBitmap {
    val bitmap = ImageBitmap(480, 240)
    val canvas = Canvas(bitmap)
    val paint = Paint()
    paint.color = Color(0xFFFFE6C0)
    canvas.drawRect(0f, 0f, 480f, 240f, paint)
    paint.color = Color(0xFFF78C57)
    canvas.drawCircle(Offset(324f, 91f), 46f, paint)
    fun ridge(color: Color, points: Path.() -> Unit) {
        paint.color = color
        canvas.drawPath(Path().apply {
            moveTo(0f, 240f)
            points()
            lineTo(480f, 240f)
            close()
        }, paint)
    }
    ridge(Color(0xFF79A9A3)) {
        lineTo(0f, 139f); lineTo(130f, 48f); lineTo(291f, 162f); lineTo(413f, 72f); lineTo(480f, 103f)
    }
    ridge(Color(0xFF15554F)) {
        lineTo(0f, 112f); lineTo(202f, 196f); lineTo(302f, 149f); lineTo(367f, 168f); lineTo(480f, 98f)
    }
    return bitmap
}
