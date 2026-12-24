package com.example.nameshareapp.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.example.nameshareapp.data.FieldType

/**
 * Crisp 24x24 stroke icons drawn as vectors,
 * so no heavy material-icons-extended dependency is needed.
 */
object NameShareIcons {

    private fun strokeIcon(
        name: String,
        strokeWidth: Float = 1.8f,
        block: ImageVector.Builder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply(block).build()

    private fun ImageVector.Builder.strokePath(
        strokeWidth: Float = 1.8f,
        pathData: PathBuilder.() -> Unit
    ) {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = pathData
        )
    }

    private fun ImageVector.Builder.fillCircle(cx: Float, cy: Float, r: Float) {
        path(
            fill = SolidColor(Color.Black),
            pathFillType = PathFillType.NonZero
        ) {
            moveTo(cx + r, cy)
            arcTo(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, cx - r, cy)
            arcTo(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, cx + r, cy)
            close()
        }
    }

    val Menu: ImageVector by lazy {
        strokeIcon("Menu") {
            strokePath(1.85f) {
                moveTo(4f, 8f); lineTo(20f, 8f)
                moveTo(4f, 16f); lineTo(20f, 16f)
            }
        }
    }

    val Nfc: ImageVector by lazy {
        strokeIcon("Nfc") {
            strokePath(1.9f) {
                moveTo(6.8f, 8.6f)
                arcTo(6.6f, 6.6f, 0f, false, true, 6.8f, 15.4f)
                moveTo(10.4f, 6.2f)
                arcTo(10.5f, 10.5f, 0f, false, true, 10.4f, 17.8f)
                moveTo(14.2f, 4f)
                arcTo(14.5f, 14.5f, 0f, false, true, 14.2f, 20f)
            }
        }
    }

    val CheckCircle: ImageVector by lazy {
        strokeIcon("CheckCircle") {
            strokePath(1.75f) {
                moveTo(21f, 12f)
                arcTo(9f, 9f, 0f, true, true, 3f, 12f)
                arcTo(9f, 9f, 0f, true, true, 21f, 12f)
                moveTo(8.5f, 12.2f); lineTo(11f, 14.7f); lineTo(15.8f, 9.6f)
            }
        }
    }

    val Bolt: ImageVector by lazy {
        strokeIcon("Bolt") {
            strokePath(2.0f) {
                moveTo(13f, 2f); lineTo(3f, 14f); lineTo(12f, 14f)
                lineTo(11f, 22f); lineTo(21f, 10f); lineTo(12f, 10f); close()
            }
        }
    }

    val Edit: ImageVector by lazy {
        strokeIcon("Edit") {
            strokePath(1.75f) {
                moveTo(12f, 20f); lineTo(21f, 20f)
                moveTo(16.5f, 3.5f)
                curveTo(17.3f, 2.7f, 18.7f, 2.7f, 19.5f, 3.5f)
                curveTo(20.3f, 4.3f, 20.3f, 5.7f, 19.5f, 6.5f)
                lineTo(7f, 19f); lineTo(3f, 20f); lineTo(4f, 16f); close()
            }
        }
    }

    val Copy: ImageVector by lazy {
        strokeIcon("Copy") {
            strokePath(1.75f) {
                moveTo(11.5f, 9f); lineTo(19.5f, 9f)
                arcTo(2.5f, 2.5f, 0f, false, true, 22f, 11.5f)
                lineTo(22f, 19.5f)
                arcTo(2.5f, 2.5f, 0f, false, true, 19.5f, 22f)
                lineTo(11.5f, 22f)
                arcTo(2.5f, 2.5f, 0f, false, true, 9f, 19.5f)
                lineTo(9f, 11.5f)
                arcTo(2.5f, 2.5f, 0f, false, true, 11.5f, 9f); close()
                moveTo(5f, 15f); lineTo(4f, 15f)
                arcTo(2f, 2f, 0f, false, true, 2f, 13f)
                lineTo(2f, 4f)
                arcTo(2f, 2f, 0f, false, true, 4f, 2f)
                lineTo(13f, 2f)
                arcTo(2f, 2f, 0f, false, true, 15f, 4f)
                lineTo(15f, 5f)
            }
        }
    }

    val Trash: ImageVector by lazy {
        strokeIcon("Trash") {
            strokePath(1.75f) {
                moveTo(3f, 6f); lineTo(21f, 6f)
                moveTo(19f, 6f); lineTo(18f, 20f)
                arcTo(2f, 2f, 0f, false, true, 16f, 22f)
                lineTo(8f, 22f)
                arcTo(2f, 2f, 0f, false, true, 6f, 20f)
                lineTo(5f, 6f)
                moveTo(10f, 11f); lineTo(10f, 17f)
                moveTo(14f, 11f); lineTo(14f, 17f)
            }
        }
    }

    val Plus: ImageVector by lazy {
        strokeIcon("Plus") {
            strokePath(2.0f) {
                moveTo(12f, 5f); lineTo(12f, 19f)
                moveTo(5f, 12f); lineTo(19f, 12f)
            }
        }
    }

    val Close: ImageVector by lazy {
        strokeIcon("Close") {
            strokePath(2.1f) {
                moveTo(18f, 6f); lineTo(6f, 18f)
                moveTo(6f, 6f); lineTo(18f, 18f)
            }
        }
    }

    val Check: ImageVector by lazy {
        strokeIcon("Check") {
            strokePath(2.2f) {
                moveTo(20f, 6f); lineTo(9f, 17f); lineTo(4f, 12f)
            }
        }
    }

    val ChevronLeft: ImageVector by lazy {
        strokeIcon("ChevronLeft") {
            strokePath(2.1f) {
                moveTo(15f, 18f); lineTo(9f, 12f); lineTo(15f, 6f)
            }
        }
    }

    val Card: ImageVector by lazy {
        strokeIcon("Card") {
            strokePath(1.8f) {
                moveTo(5f, 5f); lineTo(19f, 5f)
                arcTo(3f, 3f, 0f, false, true, 22f, 8f)
                lineTo(22f, 16f)
                arcTo(3f, 3f, 0f, false, true, 19f, 19f)
                lineTo(5f, 19f)
                arcTo(3f, 3f, 0f, false, true, 2f, 16f)
                lineTo(2f, 8f)
                arcTo(3f, 3f, 0f, false, true, 5f, 5f); close()
                moveTo(2f, 10f); lineTo(22f, 10f)
            }
        }
    }

    val PlusSquare: ImageVector by lazy {
        strokeIcon("PlusSquare") {
            strokePath(1.8f) {
                moveTo(7.5f, 3f); lineTo(16.5f, 3f)
                arcTo(4.5f, 4.5f, 0f, false, true, 21f, 7.5f)
                lineTo(21f, 16.5f)
                arcTo(4.5f, 4.5f, 0f, false, true, 16.5f, 21f)
                lineTo(7.5f, 21f)
                arcTo(4.5f, 4.5f, 0f, false, true, 3f, 16.5f)
                lineTo(3f, 7.5f)
                arcTo(4.5f, 4.5f, 0f, false, true, 7.5f, 3f); close()
                moveTo(12f, 8f); lineTo(12f, 16f)
                moveTo(8f, 12f); lineTo(16f, 12f)
            }
        }
    }

    val Activity: ImageVector by lazy {
        strokeIcon("Activity") {
            strokePath(1.8f) {
                moveTo(22f, 12f); lineTo(18f, 12f); lineTo(15f, 21f)
                lineTo(9f, 3f); lineTo(6f, 12f); lineTo(2f, 12f)
            }
        }
    }

    val Settings: ImageVector by lazy {
        strokeIcon("Settings") {
            strokePath(1.8f) {
                moveTo(15f, 12f)
                arcTo(3f, 3f, 0f, true, true, 9f, 12f)
                arcTo(3f, 3f, 0f, true, true, 15f, 12f)
                moveTo(12f, 2.5f); lineTo(13.6f, 4.6f); lineTo(16.2f, 4.2f)
                lineTo(17.1f, 6.6f); lineTo(19.6f, 7.3f); lineTo(19.4f, 9.9f)
                lineTo(21.4f, 11.6f); lineTo(20.1f, 13.8f); lineTo(20.9f, 16.3f)
                lineTo(18.7f, 17.5f); lineTo(18.1f, 20f); lineTo(15.5f, 19.9f)
                lineTo(13.7f, 21.8f); lineTo(11.3f, 20.6f); lineTo(8.9f, 21.5f)
                lineTo(7.7f, 19.2f); lineTo(5.2f, 18.7f); lineTo(5.2f, 16.1f)
                lineTo(3.1f, 14.4f); lineTo(4.3f, 12.1f); lineTo(3.4f, 9.7f)
                lineTo(5.7f, 8.4f); lineTo(6.2f, 5.9f); lineTo(8.8f, 5.8f)
                lineTo(10.5f, 3.8f); close()
            }
        }
    }

    val Info: ImageVector by lazy {
        strokeIcon("Info") {
            strokePath(1.8f) {
                moveTo(21f, 12f)
                arcTo(9f, 9f, 0f, true, true, 3f, 12f)
                arcTo(9f, 9f, 0f, true, true, 21f, 12f)
                moveTo(12f, 16f); lineTo(12f, 12f)
            }
            fillCircle(12f, 8.2f, 0.9f)
        }
    }

    val Phone: ImageVector by lazy {
        strokeIcon("Phone") {
            strokePath(1.75f) {
                moveTo(22f, 16.92f); lineTo(22f, 19.92f)
                arcTo(2f, 2f, 0f, false, true, 19.82f, 21.92f)
                curveTo(10.5f, 21.1f, 2.9f, 13.5f, 2.08f, 4.18f)
                arcTo(2f, 2f, 0f, false, true, 4.08f, 2f)
                lineTo(7.08f, 2f)
                arcTo(2f, 2f, 0f, false, true, 9.08f, 3.72f)
                lineTo(9.78f, 6.53f)
                arcTo(2f, 2f, 0f, false, true, 9.33f, 8.64f)
                lineTo(8.09f, 9.91f)
                curveTo(9.6f, 12.6f, 11.4f, 14.4f, 14.09f, 15.91f)
                lineTo(15.36f, 14.64f)
                arcTo(2f, 2f, 0f, false, true, 17.47f, 14.19f)
                lineTo(20.28f, 14.89f)
                arcTo(2f, 2f, 0f, false, true, 22f, 16.92f); close()
            }
        }
    }

    val Email: ImageVector by lazy {
        strokeIcon("Email") {
            strokePath(1.75f) {
                moveTo(4.5f, 4f); lineTo(19.5f, 4f)
                arcTo(2.5f, 2.5f, 0f, false, true, 22f, 6.5f)
                lineTo(22f, 17.5f)
                arcTo(2.5f, 2.5f, 0f, false, true, 19.5f, 20f)
                lineTo(4.5f, 20f)
                arcTo(2.5f, 2.5f, 0f, false, true, 2f, 17.5f)
                lineTo(2f, 6.5f)
                arcTo(2.5f, 2.5f, 0f, false, true, 4.5f, 4f); close()
                moveTo(22f, 6.5f); lineTo(12f, 13f); lineTo(2f, 6.5f)
            }
        }
    }

    val Instagram: ImageVector by lazy {
        strokeIcon("Instagram") {
            strokePath(1.75f) {
                moveTo(7.5f, 2.5f); lineTo(16.5f, 2.5f)
                arcTo(5f, 5f, 0f, false, true, 21.5f, 7.5f)
                lineTo(21.5f, 16.5f)
                arcTo(5f, 5f, 0f, false, true, 16.5f, 21.5f)
                lineTo(7.5f, 21.5f)
                arcTo(5f, 5f, 0f, false, true, 2.5f, 16.5f)
                lineTo(2.5f, 7.5f)
                arcTo(5f, 5f, 0f, false, true, 7.5f, 2.5f); close()
                moveTo(16.2f, 12f)
                arcTo(4.2f, 4.2f, 0f, true, true, 7.8f, 12f)
                arcTo(4.2f, 4.2f, 0f, true, true, 16.2f, 12f)
            }
            fillCircle(17.5f, 6.5f, 1.0f)
        }
    }

    val Discord: ImageVector by lazy {
        strokeIcon("Discord") {
            strokePath(1.75f) {
                moveTo(8f, 7.5f)
                curveTo(9.3f, 6.9f, 10.6f, 6.6f, 12f, 6.6f)
                curveTo(13.4f, 6.6f, 14.7f, 6.9f, 16f, 7.5f)
                lineTo(17.8f, 8.7f)
                curveTo(19f, 11.1f, 19.5f, 13.9f, 19.5f, 16.8f)
                lineTo(16.9f, 18.4f); lineTo(15.7f, 16.5f)
                curveTo(14.5f, 16.9f, 13.3f, 17.1f, 12f, 17.1f)
                curveTo(10.7f, 17.1f, 9.5f, 16.9f, 8.3f, 16.5f)
                lineTo(7.1f, 18.4f); lineTo(4.5f, 16.8f)
                curveTo(4.5f, 13.9f, 5f, 11.1f, 6.2f, 8.7f); close()
            }
            fillCircle(9.2f, 12.5f, 1.1f)
            fillCircle(14.8f, 12.5f, 1.1f)
        }
    }

    val LinkedIn: ImageVector by lazy {
        strokeIcon("LinkedIn") {
            strokePath(1.75f) {
                moveTo(6f, 3f); lineTo(18f, 3f)
                arcTo(3f, 3f, 0f, false, true, 21f, 6f)
                lineTo(21f, 18f)
                arcTo(3f, 3f, 0f, false, true, 18f, 21f)
                lineTo(6f, 21f)
                arcTo(3f, 3f, 0f, false, true, 3f, 18f)
                lineTo(3f, 6f)
                arcTo(3f, 3f, 0f, false, true, 6f, 3f); close()
                moveTo(8f, 10.5f); lineTo(8f, 16.5f)
                moveTo(12f, 16.5f); lineTo(12f, 10.5f)
                moveTo(12f, 12.3f)
                curveTo(12f, 11.2f, 13f, 10.4f, 14.2f, 10.4f)
                curveTo(15.5f, 10.4f, 16.5f, 11.2f, 16.5f, 12.7f)
                lineTo(16.5f, 16.5f)
            }
            fillCircle(8f, 7.6f, 0.9f)
        }
    }

    val WeChat: ImageVector by lazy {
        strokeIcon("WeChat") {
            strokePath(1.75f) {
                moveTo(9.5f, 15.5f)
                curveTo(6f, 15.5f, 3f, 13.2f, 3f, 10.3f)
                curveTo(3f, 7.4f, 6f, 5f, 9.5f, 5f)
                curveTo(13f, 5f, 16f, 7.3f, 16f, 10.3f)
                curveTo(16f, 11.2f, 15.7f, 12f, 15.3f, 12.7f)
                lineTo(16f, 14.9f); lineTo(13.8f, 14.1f)
                curveTo(12.6f, 15f, 11.1f, 15.5f, 9.5f, 15.5f); close()
                moveTo(16.2f, 11.4f)
                curveTo(18.8f, 11.6f, 21f, 13.4f, 21f, 15.6f)
                curveTo(21f, 16.6f, 20.6f, 17.4f, 20f, 18.1f)
                lineTo(20.6f, 19.9f); lineTo(18.7f, 19.2f)
                curveTo(18f, 19.6f, 17.1f, 19.8f, 16.2f, 19.8f)
                curveTo(14f, 19.8f, 12.1f, 18.7f, 11.6f, 17.1f)
            }
        }
    }

    val WhatsApp: ImageVector by lazy {
        strokeIcon("WhatsApp") {
            strokePath(1.75f) {
                moveTo(20.5f, 11.7f)
                arcTo(8.5f, 8.5f, 0f, false, true, 8f, 19.2f)
                lineTo(3.5f, 20.5f); lineTo(4.8f, 16.2f)
                arcTo(8.5f, 8.5f, 0f, true, true, 20.5f, 11.7f); close()
                moveTo(9.2f, 8.7f); lineTo(10.4f, 10.6f); lineTo(9.6f, 11.5f)
                curveTo(10.4f, 12.9f, 11.1f, 13.6f, 12.5f, 14.4f)
                lineTo(13.4f, 13.6f); lineTo(15.3f, 14.8f)
            }
        }
    }

    val Link: ImageVector by lazy {
        strokeIcon("Link") {
            strokePath(1.75f) {
                moveTo(10f, 13f)
                arcTo(5f, 5f, 0f, false, false, 17.54f, 13.54f)
                lineTo(20.54f, 10.54f)
                arcTo(5f, 5f, 0f, false, false, 13.47f, 3.47f)
                lineTo(11.75f, 5.18f)
                moveTo(14f, 11f)
                arcTo(5f, 5f, 0f, false, false, 6.46f, 10.46f)
                lineTo(3.46f, 13.46f)
                arcTo(5f, 5f, 0f, false, false, 10.53f, 20.53f)
                lineTo(12.24f, 18.82f)
            }
        }
    }

    val Calendar: ImageVector by lazy {
        strokeIcon("Calendar") {
            strokePath(1.75f) {
                moveTo(5f, 5f); lineTo(19f, 5f)
                arcTo(2f, 2f, 0f, false, true, 21f, 7f)
                lineTo(21f, 19f)
                arcTo(2f, 2f, 0f, false, true, 19f, 21f)
                lineTo(5f, 21f)
                arcTo(2f, 2f, 0f, false, true, 3f, 19f)
                lineTo(3f, 7f)
                arcTo(2f, 2f, 0f, false, true, 5f, 5f); close()
                moveTo(16f, 3f); lineTo(16f, 7f)
                moveTo(8f, 3f); lineTo(8f, 7f)
                moveTo(3f, 10f); lineTo(21f, 10f)
            }
        }
    }

    val MapPin: ImageVector by lazy {
        strokeIcon("MapPin") {
            strokePath(1.75f) {
                moveTo(12f, 21f)
                curveTo(16f, 17f, 19f, 13.6f, 19f, 10f)
                arcTo(7f, 7f, 0f, true, false, 5f, 10f)
                curveTo(5f, 13.6f, 8f, 17f, 12f, 21f); close()
                moveTo(14.5f, 10f)
                arcTo(2.5f, 2.5f, 0f, true, true, 9.5f, 10f)
                arcTo(2.5f, 2.5f, 0f, true, true, 14.5f, 10f)
            }
        }
    }

    val Camera: ImageVector by lazy {
        strokeIcon("Camera") {
            strokePath(1.75f) {
                moveTo(4f, 8f); lineTo(7.2f, 8f); lineTo(9f, 5.5f)
                lineTo(15f, 5.5f); lineTo(16.8f, 8f); lineTo(20f, 8f)
                arcTo(2f, 2f, 0f, false, true, 22f, 10f)
                lineTo(22f, 18f)
                arcTo(2f, 2f, 0f, false, true, 20f, 20f)
                lineTo(4f, 20f)
                arcTo(2f, 2f, 0f, false, true, 2f, 18f)
                lineTo(2f, 10f)
                arcTo(2f, 2f, 0f, false, true, 4f, 8f); close()
                moveTo(15.5f, 14f)
                arcTo(3.5f, 3.5f, 0f, true, true, 8.5f, 14f)
                arcTo(3.5f, 3.5f, 0f, true, true, 15.5f, 14f)
            }
        }
    }

    val ExternalLink: ImageVector by lazy {
        strokeIcon("ExternalLink") {
            strokePath(1.8f) {
                moveTo(14f, 4f); lineTo(20f, 4f); lineTo(20f, 10f)
                moveTo(10f, 14f); lineTo(20f, 4f)
                moveTo(18f, 13.5f); lineTo(18f, 18f)
                arcTo(2f, 2f, 0f, false, true, 16f, 20f)
                lineTo(6f, 20f)
                arcTo(2f, 2f, 0f, false, true, 4f, 18f)
                lineTo(4f, 8f)
                arcTo(2f, 2f, 0f, false, true, 6f, 6f)
                lineTo(10.5f, 6f)
            }
        }
    }

    fun forFieldType(type: FieldType): ImageVector = when (type) {
        FieldType.PHONE -> Phone
        FieldType.EMAIL -> Email
        FieldType.INSTAGRAM -> Instagram
        FieldType.DISCORD -> Discord
        FieldType.LINKEDIN -> LinkedIn
        FieldType.WECHAT -> WeChat
        FieldType.WHATSAPP -> WhatsApp
        FieldType.URL -> Link
        FieldType.BIRTHDAY -> Calendar
        FieldType.ADDRESS -> MapPin
    }
}
