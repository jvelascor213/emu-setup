package com.emusetup.app.core.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Iconos vectoriales minimalistas (trazo 1.75dp) inspirados en la maqueta dark handheld,
 * sin depender de `material-icons-extended`.
 */
object EmuIcons {

    val Home: ImageVector by lazy {
        icon("Home") {
            path(stroke = SolidColor(Color.White), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(3f, 10.5f); lineTo(12f, 3.5f); lineTo(21f, 10.5f)
                moveTo(5.5f, 9.5f); lineTo(5.5f, 20f); lineTo(18.5f, 20f); lineTo(18.5f, 9.5f)
                moveTo(9.5f, 20f); lineTo(9.5f, 14f); lineTo(14.5f, 14f); lineTo(14.5f, 20f)
            }
        }
    }

    val Cpu: ImageVector by lazy {
        icon("Cpu") {
            path(stroke = SolidColor(Color.White), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(7f, 6f); lineTo(17f, 6f); lineTo(18f, 7f); lineTo(18f, 17f); lineTo(17f, 18f); lineTo(7f, 18f); lineTo(6f, 17f); lineTo(6f, 7f); close()
                moveTo(9.5f, 9.5f); lineTo(14.5f, 9.5f); lineTo(14.5f, 14.5f); lineTo(9.5f, 14.5f); close()
                moveTo(9f, 2.5f); lineTo(9f, 6f); moveTo(15f, 2.5f); lineTo(15f, 6f)
                moveTo(9f, 18f); lineTo(9f, 21.5f); moveTo(15f, 18f); lineTo(15f, 21.5f)
                moveTo(2.5f, 9f); lineTo(6f, 9f); moveTo(2.5f, 15f); lineTo(6f, 15f)
                moveTo(18f, 9f); lineTo(21.5f, 9f); moveTo(18f, 15f); lineTo(21.5f, 15f)
            }
        }
    }

    val Folder: ImageVector by lazy {
        icon("Folder") {
            path(stroke = SolidColor(Color.White), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(3f, 6.5f); lineTo(9.5f, 6.5f); lineTo(11.5f, 9f); lineTo(21f, 9f)
                lineTo(21f, 18.5f); lineTo(3f, 18.5f); close()
            }
        }
    }

    val Gamepad: ImageVector by lazy {
        icon("Gamepad") {
            path(stroke = SolidColor(Color.White), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(6.5f, 8f); lineTo(17.5f, 8f); lineTo(20.5f, 11f); lineTo(21f, 16.5f)
                lineTo(18.5f, 18f); lineTo(15.5f, 15.5f); lineTo(8.5f, 15.5f); lineTo(5.5f, 18f)
                lineTo(3f, 16.5f); lineTo(3.5f, 11f); close()
                moveTo(7.5f, 10.5f); lineTo(7.5f, 13.5f); moveTo(6f, 12f); lineTo(9f, 12f)
                moveTo(15.5f, 11f); lineTo(15.5f, 11.3f); moveTo(17.5f, 12.7f); lineTo(17.5f, 13f)
            }
        }
    }

    val Sliders: ImageVector by lazy {
        icon("Sliders") {
            path(stroke = SolidColor(Color.White), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 7f); lineTo(9f, 7f); moveTo(13f, 7f); lineTo(20f, 7f)
                moveTo(9f, 5f); lineTo(13f, 5f); lineTo(13f, 9f); lineTo(9f, 9f); close()
                moveTo(4f, 12f); lineTo(14f, 12f); moveTo(18f, 12f); lineTo(20f, 12f)
                moveTo(14f, 10f); lineTo(18f, 10f); lineTo(18f, 14f); lineTo(14f, 14f); close()
                moveTo(4f, 17f); lineTo(7f, 17f); moveTo(11f, 17f); lineTo(20f, 17f)
                moveTo(7f, 15f); lineTo(11f, 15f); lineTo(11f, 19f); lineTo(7f, 19f); close()
            }
        }
    }

    val Key: ImageVector by lazy {
        icon("Key") {
            path(stroke = SolidColor(Color.White), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(15f, 5f); lineTo(19f, 9f); lineTo(15f, 13f); lineTo(11f, 9f); close()
                moveTo(11.5f, 12.5f); lineTo(4.5f, 19.5f)
                moveTo(7.5f, 16.5f); lineTo(9.5f, 18.5f)
                moveTo(5.5f, 18.5f); lineTo(7.5f, 20.5f)
            }
        }
    }

    val OpenExternal: ImageVector by lazy {
        icon("OpenExternal") {
            path(stroke = SolidColor(Color.White), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(14f, 4f); lineTo(20f, 4f); lineTo(20f, 10f)
                moveTo(10f, 14f); lineTo(20f, 4f)
                moveTo(19f, 13.5f); lineTo(19f, 19f); lineTo(5f, 19f); lineTo(5f, 5f); lineTo(10.5f, 5f)
            }
        }
    }

    val Code: ImageVector by lazy {
        icon("Code") {
            path(stroke = SolidColor(Color.White), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(8.5f, 7f); lineTo(3.5f, 12f); lineTo(8.5f, 17f)
                moveTo(15.5f, 7f); lineTo(20.5f, 12f); lineTo(15.5f, 17f)
                moveTo(13.5f, 5.5f); lineTo(10.5f, 18.5f)
            }
        }
    }

    val Grid: ImageVector by lazy {
        icon("Grid") {
            path(stroke = SolidColor(Color.White), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 4f); lineTo(10f, 4f); lineTo(10f, 10f); lineTo(4f, 10f); close()
                moveTo(14f, 4f); lineTo(20f, 4f); lineTo(20f, 10f); lineTo(14f, 10f); close()
                moveTo(4f, 14f); lineTo(10f, 14f); lineTo(10f, 20f); lineTo(4f, 20f); close()
                moveTo(14f, 14f); lineTo(20f, 14f); lineTo(20f, 20f); lineTo(14f, 20f); close()
            }
        }
    }

    val ListView: ImageVector by lazy {
        icon("ListView") {
            path(stroke = SolidColor(Color.White), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 6.5f); lineTo(6f, 6.5f); moveTo(9.5f, 6.5f); lineTo(20f, 6.5f)
                moveTo(4f, 12f); lineTo(6f, 12f); moveTo(9.5f, 12f); lineTo(20f, 12f)
                moveTo(4f, 17.5f); lineTo(6f, 17.5f); moveTo(9.5f, 17.5f); lineTo(20f, 17.5f)
            }
        }
    }

    val SaveDisk: ImageVector by lazy {
        icon("SaveDisk") {
            path(stroke = SolidColor(Color.White), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(5f, 4f); lineTo(16f, 4f); lineTo(20f, 8f); lineTo(20f, 20f); lineTo(4f, 20f); lineTo(4f, 5f); close()
                moveTo(8f, 4f); lineTo(8f, 9f); lineTo(15f, 9f); lineTo(15f, 4f)
                moveTo(7.5f, 20f); lineTo(7.5f, 13.5f); lineTo(16.5f, 13.5f); lineTo(16.5f, 20f)
            }
        }
    }

    val Globe: ImageVector by lazy {
        icon("Globe") {
            path(stroke = SolidColor(Color.White), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                // Círculo exterior aproximado en polígono suave de 12 lados + meridianos/ecuador
                moveTo(12f, 3f); lineTo(16.5f, 4.2f); lineTo(19.8f, 7.5f); lineTo(21f, 12f)
                lineTo(19.8f, 16.5f); lineTo(16.5f, 19.8f); lineTo(12f, 21f)
                lineTo(7.5f, 19.8f); lineTo(4.2f, 16.5f); lineTo(3f, 12f)
                lineTo(4.2f, 7.5f); lineTo(7.5f, 4.2f); close()
                moveTo(3f, 12f); lineTo(21f, 12f)
                moveTo(12f, 3f); lineTo(9.2f, 7.5f); lineTo(8.5f, 12f); lineTo(9.2f, 16.5f); lineTo(12f, 21f)
                moveTo(12f, 3f); lineTo(14.8f, 7.5f); lineTo(15.5f, 12f); lineTo(14.8f, 16.5f); lineTo(12f, 21f)
            }
        }
    }

    private inline fun icon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply(block).build()
}
