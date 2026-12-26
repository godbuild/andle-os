package com.andle.core.designsystem.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

private fun buildIcon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = "Andle.$name",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply(block).build()

private fun ImageVector.Builder.stroke(width: Float = 2f, builder: PathBuilder.() -> Unit) =
    path(
        stroke = SolidColor(Color.Black),
        strokeLineWidth = width,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        pathBuilder = builder,
    )

private fun ImageVector.Builder.fill(builder: PathBuilder.() -> Unit) =
    path(fill = SolidColor(Color.Black), pathBuilder = builder)

private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
    moveTo(cx - r, cy)
    arcToRelative(r, r, 0f, true, true, r * 2, 0f)
    arcToRelative(r, r, 0f, true, true, -r * 2, 0f)
    close()
}

private fun PathBuilder.rect(left: Float, top: Float, right: Float, bottom: Float) {
    moveTo(left, top)
    lineTo(right, top)
    lineTo(right, bottom)
    lineTo(left, bottom)
    close()
}

/** Original Andle glyphs for launcher-specific concepts that Material does not cover. */
object AndleIcons {

    val Wifi: ImageVector = buildIcon("Wifi") {
        stroke(2f) {
            moveTo(2.5f, 9f)
            quadTo(12f, 0.6f, 21.5f, 9f)
            moveTo(6f, 12.6f)
            quadTo(12f, 7f, 18f, 12.6f)
            moveTo(9.3f, 16.2f)
            quadTo(12f, 13.6f, 14.7f, 16.2f)
        }
        fill { circle(12f, 19.6f, 1.5f) }
    }

    val CellularSignal: ImageVector = buildIcon("CellularSignal") {
        stroke(3.2f) {
            moveTo(5f, 20f)
            lineTo(5f, 15.5f)
            moveTo(9.7f, 20f)
            lineTo(9.7f, 12.5f)
            moveTo(14.3f, 20f)
            lineTo(14.3f, 9.5f)
            moveTo(19f, 20f)
            lineTo(19f, 6.5f)
        }
    }

    val Palette: ImageVector = buildIcon("Palette") {
        stroke(2f) {
            moveTo(4f, 12f)
            arcToRelative(8f, 8f, 0f, true, true, 16f, 0f)
            arcToRelative(8f, 8f, 0f, true, true, -16f, 0f)
            close()
        }
        fill {
            circle(8.4f, 10.2f, 1.4f)
            circle(12f, 7.6f, 1.4f)
            circle(15.6f, 10.2f, 1.4f)
        }
    }

    val Grid: ImageVector = buildIcon("Grid") {
        fill {
            rect(3f, 3f, 10f, 10f)
            rect(14f, 3f, 21f, 10f)
            rect(3f, 14f, 10f, 21f)
            rect(14f, 14f, 21f, 21f)
        }
    }

    val Widgets: ImageVector = buildIcon("Widgets") {
        fill {
            rect(3f, 3f, 13f, 9f)
            rect(15.5f, 3f, 21f, 7f)
            rect(15.5f, 10f, 21f, 21f)
            rect(3f, 12f, 13f, 21f)
        }
    }

    val Sidebar: ImageVector = buildIcon("Sidebar") {
        stroke(2f) {
            moveTo(6f, 3f)
            lineTo(18f, 3f)
            quadTo(21f, 3f, 21f, 6f)
            lineTo(21f, 18f)
            quadTo(21f, 21f, 18f, 21f)
            lineTo(6f, 21f)
            quadTo(3f, 21f, 3f, 18f)
            lineTo(3f, 6f)
            quadTo(3f, 3f, 6f, 3f)
            close()
            moveTo(15.2f, 3.5f)
            lineTo(15.2f, 20.5f)
        }
    }

    val StatusBar: ImageVector = buildIcon("StatusBar") {
        stroke(2f) {
            moveTo(5.5f, 5f)
            lineTo(18.5f, 5f)
            quadTo(21f, 5f, 21f, 7.5f)
            lineTo(21f, 11.5f)
            quadTo(21f, 14f, 18.5f, 14f)
            lineTo(5.5f, 14f)
            quadTo(3f, 14f, 3f, 11.5f)
            lineTo(3f, 7.5f)
            quadTo(3f, 5f, 5.5f, 5f)
            close()
        }
        fill {
            rect(6f, 7.5f, 10.5f, 11.5f)
            circle(17.6f, 9.5f, 1.3f)
            rect(7f, 17.5f, 17f, 19.5f)
        }
    }

    val Navigation: ImageVector = buildIcon("Navigation") {
        stroke(2f) {
            moveTo(8.4f, 6.4f)
            lineTo(2.8f, 12f)
            lineTo(8.4f, 17.6f)
            moveTo(12f, 9.8f)
            arcToRelative(2.2f, 2.2f, 0f, true, true, 0f, 0.01f)
            close()
            rect(15.6f, 9.6f, 20.6f, 14.6f)
        }
    }

    val Bell: ImageVector = buildIcon("Bell") {
        stroke(2f) {
            moveTo(5.5f, 17.5f)
            lineTo(18.5f, 17.5f)
            moveTo(7f, 17.5f)
            lineTo(7f, 10.5f)
            quadTo(7f, 5.5f, 12f, 5.5f)
            quadTo(17f, 5.5f, 17f, 10.5f)
            lineTo(17f, 17.5f)
            moveTo(10.4f, 20.4f)
            quadTo(12f, 21.6f, 13.6f, 20.4f)
        }
    }

    val Library: ImageVector = buildIcon("Library") {
        fill {
            rect(4f, 4.5f, 20f, 8f)
            rect(4f, 10.25f, 20f, 13.75f)
            rect(4f, 16f, 20f, 19.5f)
        }
    }

    val Shield: ImageVector = buildIcon("Shield") {
        stroke(2f) {
            moveTo(12f, 3f)
            lineTo(19f, 6f)
            lineTo(19f, 12f)
            quadTo(19f, 17.5f, 12f, 21f)
            quadTo(5f, 17.5f, 5f, 12f)
            lineTo(5f, 6f)
            close()
            moveTo(8.8f, 12f)
            lineTo(11.2f, 14.4f)
            lineTo(15.4f, 9.8f)
        }
    }

    val Database: ImageVector = buildIcon("Database") {
        stroke(2f) {
            moveTo(5f, 7f)
            quadTo(12f, 3.5f, 19f, 7f)
            lineTo(19f, 17f)
            quadTo(12f, 20.5f, 5f, 17f)
            close()
            moveTo(5f, 12f)
            quadTo(12f, 15.5f, 19f, 12f)
        }
    }

    val Sun: ImageVector = buildIcon("Sun") {
        stroke(2f) {
            moveTo(8f, 12f)
            arcToRelative(4f, 4f, 0f, true, true, 8f, 0f)
            arcToRelative(4f, 4f, 0f, true, true, -8f, 0f)
            close()
            moveTo(12f, 1.8f); lineTo(12f, 4.6f)
            moveTo(12f, 19.4f); lineTo(12f, 22.2f)
            moveTo(1.8f, 12f); lineTo(4.6f, 12f)
            moveTo(19.4f, 12f); lineTo(22.2f, 12f)
            moveTo(4.8f, 4.8f); lineTo(6.8f, 6.8f)
            moveTo(17.2f, 17.2f); lineTo(19.2f, 19.2f)
            moveTo(4.8f, 19.2f); lineTo(6.8f, 17.2f)
            moveTo(17.2f, 6.8f); lineTo(19.2f, 4.8f)
        }
    }

    val Clock: ImageVector = buildIcon("Clock") {
        stroke(2f) {
            moveTo(4f, 12f)
            arcToRelative(8f, 8f, 0f, true, true, 16f, 0f)
            arcToRelative(8f, 8f, 0f, true, true, -16f, 0f)
            close()
            moveTo(12f, 7.5f)
            lineTo(12f, 12f)
            lineTo(15.5f, 14f)
        }
    }

    val Calendar: ImageVector = buildIcon("Calendar") {
        stroke(2f) {
            moveTo(6f, 5f)
            lineTo(18f, 5f)
            quadTo(20.5f, 5f, 20.5f, 7.5f)
            lineTo(20.5f, 18f)
            quadTo(20.5f, 20.5f, 18f, 20.5f)
            lineTo(6f, 20.5f)
            quadTo(3.5f, 20.5f, 3.5f, 18f)
            lineTo(3.5f, 7.5f)
            quadTo(3.5f, 5f, 6f, 5f)
            close()
            moveTo(3.5f, 9.8f); lineTo(20.5f, 9.8f)
            moveTo(8f, 3f); lineTo(8f, 6.2f)
            moveTo(16f, 3f); lineTo(16f, 6.2f)
        }
    }

    val Battery: ImageVector = buildIcon("Battery") {
        stroke(2f) {
            moveTo(6f, 7f)
            lineTo(18f, 7f)
            quadTo(21f, 7f, 21f, 10f)
            lineTo(21f, 14f)
            quadTo(21f, 17f, 18f, 17f)
            lineTo(6f, 17f)
            quadTo(3f, 17f, 3f, 14f)
            lineTo(3f, 10f)
            quadTo(3f, 7f, 6f, 7f)
            close()
        }
        fill {
            rect(5.4f, 9.4f, 15.2f, 14.6f)
            rect(21.6f, 10.2f, 22.8f, 13.8f)
        }
    }

    val Folder: ImageVector = buildIcon("Folder") {
        fill {
            moveTo(3f, 7f)
            quadTo(3f, 5f, 5f, 5f)
            lineTo(9.4f, 5f)
            lineTo(11.4f, 7.4f)
            lineTo(19f, 7.4f)
            quadTo(21f, 7.4f, 21f, 9.4f)
            lineTo(21f, 17f)
            quadTo(21f, 19f, 19f, 19f)
            lineTo(5f, 19f)
            quadTo(3f, 19f, 3f, 17f)
            close()
        }
    }

    val Volume: ImageVector = buildIcon("Volume") {
        stroke(2f) {
            moveTo(4f, 9.5f)
            lineTo(8f, 9.5f)
            lineTo(12.5f, 5.5f)
            lineTo(12.5f, 18.5f)
            lineTo(8f, 14.5f)
            lineTo(4f, 14.5f)
            close()
            moveTo(16f, 9f)
            quadTo(18.5f, 12f, 16f, 15f)
            moveTo(18.5f, 6.5f)
            quadTo(22.5f, 12f, 18.5f, 17.5f)
        }
    }

    val Plane: ImageVector = buildIcon("Plane") {
        stroke(1.8f) {
            moveTo(12f, 3f)
            quadTo(13.5f, 3f, 13.5f, 6f)
            lineTo(13.5f, 9.5f)
            lineTo(21f, 13.5f)
            lineTo(21f, 15.5f)
            lineTo(13.5f, 13.5f)
            lineTo(13.5f, 17.5f)
            lineTo(16f, 19.5f)
            lineTo(16f, 21f)
            lineTo(12f, 20f)
            lineTo(8f, 21f)
            lineTo(8f, 19.5f)
            lineTo(10.5f, 17.5f)
            lineTo(10.5f, 13.5f)
            lineTo(3f, 15.5f)
            lineTo(3f, 13.5f)
            lineTo(10.5f, 9.5f)
            lineTo(10.5f, 6f)
            quadTo(10.5f, 3f, 12f, 3f)
            close()
        }
    }

    val Bluetooth: ImageVector = buildIcon("Bluetooth") {
        stroke(2f) {
            moveTo(7f, 7.5f)
            lineTo(17f, 16.5f)
            lineTo(12f, 21f)
            lineTo(12f, 3f)
            lineTo(17f, 7.5f)
            lineTo(7f, 16.5f)
        }
    }

    val Rotate: ImageVector = buildIcon("Rotate") {
        stroke(2f) {
            moveTo(5f, 9f)
            arcToRelative(8f, 8f, 0f, true, true, 14.2f, 4.5f)
            moveTo(20.8f, 8.4f)
            lineTo(19.4f, 14f)
            lineTo(14.4f, 12.2f)
        }
    }

    /** Three sliders: opens the Control Centre. */
    val Controls: ImageVector = buildIcon("Controls") {
        stroke(2f) {
            moveTo(4f, 7f); lineTo(20f, 7f)
            moveTo(4f, 12f); lineTo(20f, 12f)
            moveTo(4f, 17f); lineTo(20f, 17f)
        }
        fill {
            circle(9f, 7f, 2.1f)
            circle(15.4f, 12f, 2.1f)
            circle(8.2f, 17f, 2.1f)
        }
    }

    /** Dynamic Port pill. */
    val Island: ImageVector = buildIcon("Island") {
        stroke(2f) {
            moveTo(4.5f, 9f)
            quadTo(4.5f, 5.5f, 8f, 5.5f)
            lineTo(16f, 5.5f)
            quadTo(19.5f, 5.5f, 19.5f, 9f)
            lineTo(19.5f, 10.5f)
            quadTo(19.5f, 14f, 16f, 14f)
            lineTo(8f, 14f)
            quadTo(4.5f, 14f, 4.5f, 10.5f)
            close()
            moveTo(8.6f, 18.6f)
            lineTo(15.4f, 18.6f)
        }
        fill { circle(16f, 9.8f, 1.5f) }
    }

    val Timer: ImageVector = buildIcon("Timer") {
        stroke(2f) {
            moveTo(5f, 13f)
            arcToRelative(7f, 7f, 0f, true, false, 14f, 0f)
            arcToRelative(7f, 7f, 0f, true, false, -14f, 0f)
            close()
            moveTo(12f, 9.2f); lineTo(12f, 13f); lineTo(14.6f, 14.8f)
            moveTo(9.6f, 3.2f); lineTo(14.4f, 3.2f)
            moveTo(18.4f, 5.8f); lineTo(19.8f, 4.4f)
        }
    }

    val Stopwatch: ImageVector = buildIcon("Stopwatch") {
        stroke(2f) {
            moveTo(5f, 13.5f)
            arcToRelative(7f, 7f, 0f, true, false, 14f, 0f)
            arcToRelative(7f, 7f, 0f, true, false, -14f, 0f)
            close()
            moveTo(12f, 13.5f); lineTo(12f, 9.6f)
            moveTo(10f, 2.8f); lineTo(14f, 2.8f)
            moveTo(18.6f, 6.4f); lineTo(20f, 5f)
        }
    }

    val Record: ImageVector = buildIcon("Record") {
        stroke(2f) {
            moveTo(4.5f, 12f)
            arcToRelative(7.5f, 7.5f, 0f, true, false, 15f, 0f)
            arcToRelative(7.5f, 7.5f, 0f, true, false, -15f, 0f)
            close()
        }
        fill { circle(12f, 12f, 3.2f) }
    }

    val Hotspot: ImageVector = buildIcon("Hotspot") {
        stroke(2f) {
            moveTo(8.4f, 10f)
            quadTo(12f, 6.6f, 15.6f, 10f)
            moveTo(5.6f, 7f)
            quadTo(12f, 1.4f, 18.4f, 7f)
            moveTo(12f, 12.5f); lineTo(12f, 21f)
        }
        fill { circle(12f, 13.6f, 2.1f) }
    }

    val Bolt: ImageVector = buildIcon("Bolt") {
        fill {
            moveTo(13.2f, 2.4f)
            lineTo(5.4f, 13.6f)
            lineTo(11f, 13.6f)
            lineTo(10f, 21.6f)
            lineTo(18.6f, 9.8f)
            lineTo(12.8f, 9.8f)
            close()
        }
    }

    val Unlock: ImageVector = buildIcon("Unlock") {
        stroke(2f) {
            moveTo(6f, 11f); lineTo(18f, 11f)
            quadTo(19.5f, 11f, 19.5f, 12.5f); lineTo(19.5f, 19f)
            quadTo(19.5f, 20.5f, 18f, 20.5f); lineTo(6f, 20.5f)
            quadTo(4.5f, 20.5f, 4.5f, 19f); lineTo(4.5f, 12.5f)
            quadTo(4.5f, 11f, 6f, 11f); close()
            moveTo(8f, 11f); lineTo(8f, 7.5f)
            quadTo(8f, 4.2f, 12f, 4.2f)
            quadTo(15f, 4.2f, 15.6f, 6.4f)
        }
        fill { circle(12f, 15.6f, 1.5f) }
    }

    val Phone: ImageVector = buildIcon("Phone") {
        stroke(2f) {
            moveTo(5f, 4.5f); lineTo(9f, 4f); lineTo(10.6f, 8.4f); lineTo(8.4f, 10f)
            quadTo(9.8f, 13.2f, 13f, 15.4f); lineTo(15f, 13.2f); lineTo(19.6f, 15f); lineTo(19f, 19.2f)
            quadTo(11.2f, 19.5f, 6.6f, 14.4f)
            quadTo(3.8f, 10f, 5f, 4.5f)
            close()
        }
    }

    val Leaf: ImageVector = buildIcon("Leaf") {
        stroke(2f) {
            moveTo(5f, 19f)
            quadTo(5f, 6f, 19f, 5f)
            quadTo(19f, 18f, 8f, 19f)
            moveTo(6f, 18f); lineTo(14f, 10f)
        }
    }

    val Lock: ImageVector = buildIcon("Lock") {
        stroke(2.2f) {
            moveTo(7.5f, 10.5f)
            lineTo(7.5f, 8f)
            arcToRelative(4.5f, 4.5f, 0f, true, true, 9f, 0f)
            lineTo(16.5f, 10.5f)
        }
        fill {
            rect(5f, 10.5f, 19f, 20f)
        }
        stroke(2.2f) {
            moveTo(12f, 13.8f)
            lineTo(12f, 17f)
        }
    }

    val Music: ImageVector = buildIcon("Music") {
        fill {
            circle(8f, 17.4f, 2.6f)
            rect(9.8f, 5.4f, 11.6f, 17.4f)
            rect(9.8f, 5.4f, 19.2f, 7.4f)
            circle(15.4f, 15.2f, 2.6f)
            rect(17.2f, 3.4f, 19f, 15.2f)
            rect(17.2f, 3.4f, 19.2f, 5.4f)
        }
    }

    val Pause: ImageVector = buildIcon("Pause") {
        fill {
            rect(6.5f, 5f, 10.5f, 19f)
            rect(13.5f, 5f, 17.5f, 19f)
        }
    }

    val Refresh: ImageVector = buildIcon("Refresh") {
        stroke(2f) {
            moveTo(19f, 12f)
            arcToRelative(7f, 7f, 0f, true, true, -2.2f, 5.1f)
            moveTo(19.4f, 6.6f); lineTo(19f, 12f); lineTo(13.8f, 10.6f)
        }
    }

    val Eye: ImageVector = buildIcon("Eye") {
        stroke(2f) {
            moveTo(2.5f, 12f)
            curveTo(5f, 7.2f, 8.4f, 5.6f, 12f, 5.6f)
            curveTo(15.6f, 5.6f, 19f, 7.2f, 21.5f, 12f)
            curveTo(19f, 16.8f, 15.6f, 18.4f, 12f, 18.4f)
            curveTo(8.4f, 18.4f, 5f, 16.8f, 2.5f, 12f)
            close()
            circle(12f, 12f, 3.1f)
        }
    }

    val EyeOff: ImageVector = buildIcon("EyeOff") {
        stroke(2f) {
            moveTo(2.5f, 12f)
            curveTo(4f, 8.9f, 6.4f, 6.9f, 9.4f, 6.2f)
            moveTo(14.6f, 6.4f)
            curveTo(17.2f, 7.2f, 19.5f, 9.1f, 21.5f, 12f)
            curveTo(20.1f, 14.7f, 18f, 16.5f, 15.4f, 17.4f)
            moveTo(10f, 17.7f)
            curveTo(7.2f, 17f, 4.8f, 15.2f, 2.5f, 12f)
            moveTo(9.9f, 9.9f)
            curveTo(10.4f, 9.4f, 11.2f, 9f, 12f, 9f)
            curveTo(13.7f, 9f, 15f, 10.3f, 15f, 12f)
            curveTo(15f, 12.8f, 14.6f, 13.6f, 14.1f, 14.1f)
            moveTo(3.5f, 3.5f); lineTo(20.5f, 20.5f)
        }
    }
}
