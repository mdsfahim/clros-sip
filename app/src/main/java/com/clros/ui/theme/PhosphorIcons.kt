package com.clros.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Custom Phosphor-style geometric vector icon library (24x24 viewport, uniform 1.85dp rounded
 * strokes and crisp filled state variants). Replaces Material Icons across CLros Sip per B6.
 */
object PhosphorIcons {

    private fun stroked(
        name: String,
        strokeWidth: Float = 1.85f,
        block: PathBuilder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block
        )
    }.build()

    private fun filled(
        name: String,
        block: PathBuilder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            pathFillType = PathFillType.NonZero,
            pathBuilder = block
        )
    }.build()

    val ArrowLeft: ImageVector by lazy {
        stroked("PhArrowLeft") {
            moveTo(19f, 12f)
            lineTo(5f, 12f)
            moveTo(11f, 6f)
            lineTo(5f, 12f)
            lineTo(11f, 18f)
        }
    }

    val ArrowUpLeft: ImageVector by lazy {
        stroked("PhArrowUpLeft") {
            moveTo(17f, 17f)
            lineTo(7f, 7f)
            moveTo(15f, 7f)
            lineTo(7f, 7f)
            lineTo(7f, 15f)
        }
    }

    val CaretRight: ImageVector by lazy {
        stroked("PhCaretRight") {
            moveTo(9f, 5f)
            lineTo(16f, 12f)
            lineTo(9f, 19f)
        }
    }

    val CaretDown: ImageVector by lazy {
        stroked("PhCaretDown") {
            moveTo(5f, 9f)
            lineTo(12f, 16f)
            lineTo(19f, 9f)
        }
    }

    val CaretUp: ImageVector by lazy {
        stroked("PhCaretUp") {
            moveTo(5f, 15f)
            lineTo(12f, 8f)
            lineTo(19f, 15f)
        }
    }

    val Plus: ImageVector by lazy {
        stroked("PhPlus") {
            moveTo(12f, 5f)
            lineTo(12f, 19f)
            moveTo(5f, 12f)
            lineTo(19f, 12f)
        }
    }

    val X: ImageVector by lazy {
        stroked("PhX") {
            moveTo(18f, 6f)
            lineTo(6f, 18f)
            moveTo(6f, 6f)
            lineTo(18f, 18f)
        }
    }

    val Check: ImageVector by lazy {
        stroked("PhCheck", 2.0f) {
            moveTo(4.5f, 12.5f)
            lineTo(9.5f, 17.5f)
            lineTo(19.5f, 7.5f)
        }
    }

    val CheckCircle: ImageVector by lazy {
        stroked("PhCheckCircle") {
            moveTo(21f, 12f)
            arcTo(9f, 9f, 0f, true, true, 3f, 12f)
            arcTo(9f, 9f, 0f, true, true, 21f, 12f)
            moveTo(8.5f, 12.3f)
            lineTo(10.8f, 14.6f)
            lineTo(15.6f, 9.6f)
        }
    }

    val Phone: ImageVector by lazy {
        stroked("PhPhone") {
            moveTo(8.6f, 4.5f)
            lineTo(10.5f, 8.6f)
            lineTo(8.4f, 10.2f)
            curveTo(9.5f, 12.4f, 11.6f, 14.5f, 13.8f, 15.6f)
            lineTo(15.4f, 13.5f)
            lineTo(19.5f, 15.4f)
            lineTo(19.5f, 18.4f)
            curveTo(19.5f, 19.3f, 18.7f, 20f, 17.8f, 19.9f)
            curveTo(10.4f, 19.1f, 4.9f, 13.6f, 4.1f, 6.2f)
            curveTo(4f, 5.3f, 4.7f, 4.5f, 5.6f, 4.5f)
            close()
        }
    }

    val PhoneFilled: ImageVector by lazy {
        filled("PhPhoneFilled") {
            moveTo(8.7f, 3.8f)
            curveTo(8.3f, 3.3f, 7.6f, 3f, 7f, 3.1f)
            lineTo(4.8f, 3.5f)
            curveTo(3.8f, 3.7f, 3.1f, 4.6f, 3.2f, 5.6f)
            curveTo(4.1f, 13.8f, 10.2f, 19.9f, 18.4f, 20.8f)
            curveTo(19.4f, 20.9f, 20.3f, 20.2f, 20.5f, 19.2f)
            lineTo(20.9f, 17f)
            curveTo(21f, 16.4f, 20.7f, 15.7f, 20.2f, 15.3f)
            lineTo(16.6f, 13.3f)
            curveTo(16f, 13f, 15.2f, 13.1f, 14.7f, 13.6f)
            lineTo(13.5f, 14.9f)
            curveTo(11.6f, 13.8f, 10.2f, 12.4f, 9.1f, 10.5f)
            lineTo(10.4f, 9.3f)
            curveTo(10.9f, 8.8f, 11f, 8f, 10.7f, 7.4f)
            close()
        }
    }

    val PhoneDisconnect: ImageVector by lazy {
        filled("PhPhoneDisconnect") {
            moveTo(21.4f, 14.1f)
            curveTo(19.1f, 11.7f, 15.7f, 10.3f, 12f, 10.3f)
            curveTo(8.3f, 10.3f, 4.9f, 11.7f, 2.6f, 14.1f)
            curveTo(2.1f, 14.6f, 2.1f, 15.4f, 2.6f, 15.9f)
            lineTo(4.4f, 17.6f)
            curveTo(4.9f, 18.1f, 5.7f, 18.1f, 6.2f, 17.6f)
            lineTo(8.1f, 15.8f)
            curveTo(8.4f, 15.5f, 8.6f, 15.1f, 8.6f, 14.6f)
            lineTo(8.6f, 13.3f)
            curveTo(9.7f, 12.9f, 10.8f, 12.7f, 12f, 12.7f)
            curveTo(13.2f, 12.7f, 14.3f, 12.9f, 15.4f, 13.3f)
            lineTo(15.4f, 14.6f)
            curveTo(15.4f, 15.1f, 15.6f, 15.5f, 15.9f, 15.8f)
            lineTo(17.8f, 17.6f)
            curveTo(18.3f, 18.1f, 19.1f, 18.1f, 19.6f, 17.6f)
            lineTo(21.4f, 15.9f)
            curveTo(21.9f, 15.4f, 21.9f, 14.6f, 21.4f, 14.1f)
            close()
        }
    }

    val PhoneOutgoing: ImageVector by lazy {
        stroked("PhPhoneOutgoing") {
            moveTo(7f, 17f)
            lineTo(17f, 7f)
            moveTo(10f, 7f)
            lineTo(17f, 7f)
            lineTo(17f, 14f)
        }
    }

    val PhoneIncoming: ImageVector by lazy {
        stroked("PhPhoneIncoming") {
            moveTo(17f, 7f)
            lineTo(7f, 17f)
            moveTo(14f, 17f)
            lineTo(7f, 17f)
            lineTo(7f, 10f)
        }
    }

    val PhoneMissed: ImageVector by lazy {
        stroked("PhPhoneMissed") {
            moveTo(19f, 8f)
            lineTo(12f, 15f)
            lineTo(5f, 8f)
            moveTo(5f, 13f)
            lineTo(5f, 8f)
            lineTo(10f, 8f)
        }
    }

    val ChatCircleText: ImageVector by lazy {
        stroked("PhChatCircleText") {
            moveTo(4.5f, 19.5f)
            lineTo(5.8f, 15.8f)
            curveTo(4.6f, 14.4f, 4f, 12.7f, 4f, 10.8f)
            curveTo(4f, 6.8f, 7.6f, 3.8f, 12f, 3.8f)
            curveTo(16.4f, 3.8f, 20f, 6.8f, 20f, 10.8f)
            curveTo(20f, 14.8f, 16.4f, 17.8f, 12f, 17.8f)
            curveTo(10.5f, 17.8f, 9.1f, 17.4f, 7.9f, 16.8f)
            close()
            moveTo(9f, 9.8f)
            lineTo(15f, 9.8f)
            moveTo(9f, 13f)
            lineTo(13f, 13f)
        }
    }

    val Backspace: ImageVector by lazy {
        stroked("PhBackspace") {
            moveTo(8.5f, 5.5f)
            lineTo(19.5f, 5.5f)
            curveTo(20.3f, 5.5f, 21f, 6.2f, 21f, 7f)
            lineTo(21f, 17f)
            curveTo(21f, 17.8f, 20.3f, 18.5f, 19.5f, 18.5f)
            lineTo(8.5f, 18.5f)
            lineTo(3.2f, 12f)
            close()
            moveTo(12.2f, 9.5f)
            lineTo(16.8f, 14.5f)
            moveTo(16.8f, 9.5f)
            lineTo(12.2f, 14.5f)
        }
    }

    val Keypad: ImageVector by lazy {
        filled("PhKeypad") {
            val cols = listOf(6.5f, 12f, 17.5f)
            val rows = listOf(5.5f, 10.5f, 15.5f)
            val r = 1.65f
            for (y in rows) {
                for (x in cols) {
                    moveTo(x + r, y)
                    arcTo(r, r, 0f, true, true, x - r, y)
                    arcTo(r, r, 0f, true, true, x + r, y)
                }
            }
            moveTo(12f + r, 20.2f)
            arcTo(r, r, 0f, true, true, 12f - r, 20.2f)
            arcTo(r, r, 0f, true, true, 12f + r, 20.2f)
        }
    }

    val Microphone: ImageVector by lazy {
        stroked("PhMicrophone") {
            moveTo(12f, 3.5f)
            curveTo(13.9f, 3.5f, 15.3f, 4.9f, 15.3f, 6.8f)
            lineTo(15.3f, 11.7f)
            curveTo(15.3f, 13.6f, 13.9f, 15f, 12f, 15f)
            curveTo(10.1f, 15f, 8.7f, 13.6f, 8.7f, 11.7f)
            lineTo(8.7f, 6.8f)
            curveTo(8.7f, 4.9f, 10.1f, 3.5f, 12f, 3.5f)
            close()
            moveTo(5.8f, 11.5f)
            curveTo(5.8f, 14.9f, 8.6f, 17.7f, 12f, 17.7f)
            curveTo(15.4f, 17.7f, 18.2f, 14.9f, 18.2f, 11.5f)
            moveTo(12f, 17.7f)
            lineTo(12f, 21f)
            moveTo(9f, 21f)
            lineTo(15f, 21f)
        }
    }

    val MicrophoneSlash: ImageVector by lazy {
        stroked("PhMicrophoneSlash") {
            moveTo(4f, 4f)
            lineTo(20f, 20f)
            moveTo(9.2f, 5.2f)
            curveTo(9.9f, 4.1f, 10.9f, 3.5f, 12f, 3.5f)
            curveTo(13.9f, 3.5f, 15.3f, 4.9f, 15.3f, 6.8f)
            lineTo(15.3f, 11.2f)
            moveTo(8.7f, 9f)
            lineTo(8.7f, 11.7f)
            curveTo(8.7f, 13.6f, 10.1f, 15f, 12f, 15f)
            curveTo(12.7f, 15f, 13.4f, 14.8f, 13.9f, 14.4f)
            moveTo(5.8f, 11.5f)
            curveTo(5.8f, 14.9f, 8.6f, 17.7f, 12f, 17.7f)
            curveTo(13.6f, 17.7f, 15f, 17.1f, 16.1f, 16.1f)
            moveTo(12f, 17.7f)
            lineTo(12f, 21f)
            moveTo(9f, 21f)
            lineTo(15f, 21f)
        }
    }

    val SpeakerHigh: ImageVector by lazy {
        stroked("PhSpeakerHigh") {
            moveTo(4f, 9.5f)
            lineTo(8f, 9.5f)
            lineTo(13f, 5.5f)
            lineTo(13f, 18.5f)
            lineTo(8f, 14.5f)
            lineTo(4f, 14.5f)
            close()
            moveTo(16.3f, 9.2f)
            curveTo(17.5f, 10.4f, 17.5f, 13.6f, 16.3f, 14.8f)
            moveTo(18.8f, 6.8f)
            curveTo(21.2f, 9.2f, 21.2f, 14.8f, 18.8f, 17.2f)
        }
    }

    val SpeakerLow: ImageVector by lazy {
        stroked("PhSpeakerLow") {
            moveTo(5f, 9.5f)
            lineTo(9f, 9.5f)
            lineTo(14f, 5.5f)
            lineTo(14f, 18.5f)
            lineTo(9f, 14.5f)
            lineTo(5f, 14.5f)
            close()
            moveTo(17.5f, 9.4f)
            curveTo(18.7f, 10.6f, 18.7f, 13.4f, 17.5f, 14.6f)
        }
    }

    val Bell: ImageVector by lazy {
        stroked("PhBell") {
            moveTo(5.6f, 10.5f)
            curveTo(5.6f, 6.9f, 8.4f, 4f, 12f, 4f)
            curveTo(15.6f, 4f, 18.4f, 6.9f, 18.4f, 10.5f)
            curveTo(18.4f, 14.5f, 19.6f, 16.4f, 20.4f, 17.4f)
            lineTo(3.6f, 17.4f)
            curveTo(4.4f, 16.4f, 5.6f, 14.5f, 5.6f, 10.5f)
            close()
            moveTo(9.8f, 17.6f)
            curveTo(10.1f, 19.2f, 11f, 20f, 12f, 20f)
            curveTo(13f, 20f, 13.9f, 19.2f, 14.2f, 17.6f)
        }
    }

    val BellSlash: ImageVector by lazy {
        stroked("PhBellSlash") {
            moveTo(4f, 3.8f)
            lineTo(20f, 20.2f)
            moveTo(18.4f, 14.4f)
            curveTo(18.3f, 13.2f, 18.4f, 11.8f, 18.4f, 10.5f)
            curveTo(18.4f, 6.9f, 15.6f, 4f, 12f, 4f)
            curveTo(10.6f, 4f, 9.4f, 4.4f, 8.4f, 5.2f)
            moveTo(5.9f, 8.6f)
            curveTo(5.7f, 9.2f, 5.6f, 9.8f, 5.6f, 10.5f)
            curveTo(5.6f, 14.5f, 4.4f, 16.4f, 3.6f, 17.4f)
            lineTo(17.2f, 17.4f)
            moveTo(9.8f, 17.6f)
            curveTo(10.1f, 19.2f, 11f, 20f, 12f, 20f)
            curveTo(13f, 20f, 13.9f, 19.2f, 14.2f, 17.6f)
        }
    }

    val Play: ImageVector by lazy {
        filled("PhPlay") {
            moveTo(7.5f, 5.3f)
            curveTo(7.5f, 4.4f, 8.5f, 3.8f, 9.3f, 4.3f)
            lineTo(18.8f, 10.9f)
            curveTo(19.5f, 11.4f, 19.5f, 12.6f, 18.8f, 13.1f)
            lineTo(9.3f, 19.7f)
            curveTo(8.5f, 20.2f, 7.5f, 19.6f, 7.5f, 18.7f)
            close()
        }
    }

    val Pause: ImageVector by lazy {
        filled("PhPause") {
            moveTo(6.5f, 5f)
            curveTo(6.5f, 4.4f, 7f, 4f, 7.6f, 4f)
            lineTo(9.8f, 4f)
            curveTo(10.4f, 4f, 10.9f, 4.4f, 10.9f, 5f)
            lineTo(10.9f, 19f)
            curveTo(10.9f, 19.6f, 10.4f, 20f, 9.8f, 20f)
            lineTo(7.6f, 20f)
            curveTo(7f, 20f, 6.5f, 19.6f, 6.5f, 19f)
            close()
            moveTo(13.1f, 5f)
            curveTo(13.1f, 4.4f, 13.6f, 4f, 14.2f, 4f)
            lineTo(16.4f, 4f)
            curveTo(17f, 4f, 17.5f, 4.4f, 17.5f, 5f)
            lineTo(17.5f, 19f)
            curveTo(17.5f, 19.6f, 17f, 20f, 16.4f, 20f)
            lineTo(14.2f, 20f)
            curveTo(13.6f, 20f, 13.1f, 19.6f, 13.1f, 19f)
            close()
        }
    }

    val Record: ImageVector by lazy {
        ImageVector.Builder(
            name = "PhRecord",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f
            ) {
                moveTo(21f, 12f)
                arcTo(9f, 9f, 0f, true, true, 3f, 12f)
                arcTo(9f, 9f, 0f, true, true, 21f, 12f)
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(16.2f, 12f)
                arcTo(4.2f, 4.2f, 0f, true, true, 7.8f, 12f)
                arcTo(4.2f, 4.2f, 0f, true, true, 16.2f, 12f)
            }
        }.build()
    }

    val Waveform: ImageVector by lazy {
        stroked("PhWaveform") {
            moveTo(4f, 10f); lineTo(4f, 14f)
            moveTo(8f, 6.5f); lineTo(8f, 17.5f)
            moveTo(12f, 4f); lineTo(12f, 20f)
            moveTo(16f, 7.5f); lineTo(16f, 16.5f)
            moveTo(20f, 10.5f); lineTo(20f, 13.5f)
        }
    }

    val Ear: ImageVector by lazy {
        stroked("PhEar") {
            moveTo(6.5f, 10.5f)
            curveTo(6.5f, 6.9f, 9.2f, 4f, 12.6f, 4f)
            curveTo(16f, 4f, 18.5f, 6.5f, 18.5f, 9.9f)
            curveTo(18.5f, 12.5f, 16.8f, 14f, 15.2f, 15.5f)
            curveTo(14f, 16.6f, 13.7f, 17.6f, 13.3f, 18.6f)
            curveTo(12.8f, 19.7f, 11.7f, 20.3f, 10.5f, 20.2f)
            curveTo(9.1f, 20f, 8.2f, 18.9f, 8.2f, 17.5f)
            moveTo(10f, 10.5f)
            curveTo(10f, 8.9f, 11.2f, 7.6f, 12.7f, 7.6f)
            curveTo(14.1f, 7.6f, 15.2f, 8.7f, 15.2f, 10.1f)
            curveTo(15.2f, 11.5f, 13.8f, 12.4f, 12.5f, 13.3f)
        }
    }

    val User: ImageVector by lazy {
        stroked("PhUser") {
            moveTo(16f, 8.5f)
            arcTo(4f, 4f, 0f, true, true, 8f, 8.5f)
            arcTo(4f, 4f, 0f, true, true, 16f, 8.5f)
            moveTo(4.5f, 20f)
            curveTo(5.6f, 16.7f, 8.5f, 14.8f, 12f, 14.8f)
            curveTo(15.5f, 14.8f, 18.4f, 16.7f, 19.5f, 20f)
        }
    }

    val UserPlus: ImageVector by lazy {
        stroked("PhUserPlus") {
            moveTo(13.5f, 8.5f)
            arcTo(3.8f, 3.8f, 0f, true, true, 5.9f, 8.5f)
            arcTo(3.8f, 3.8f, 0f, true, true, 13.5f, 8.5f)
            moveTo(3.2f, 19.8f)
            curveTo(4.2f, 16.8f, 6.7f, 15f, 9.7f, 15f)
            curveTo(12.7f, 15f, 15.2f, 16.8f, 16.2f, 19.8f)
            moveTo(18.5f, 8.5f); lineTo(18.5f, 14.5f)
            moveTo(15.5f, 11.5f); lineTo(21.5f, 11.5f)
        }
    }

    val UserGear: ImageVector by lazy {
        stroked("PhUserGear") {
            moveTo(13.5f, 8.2f)
            arcTo(3.7f, 3.7f, 0f, true, true, 6.1f, 8.2f)
            arcTo(3.7f, 3.7f, 0f, true, true, 13.5f, 8.2f)
            moveTo(3.2f, 19.5f)
            curveTo(4.3f, 16.6f, 6.8f, 14.8f, 9.8f, 14.8f)
            curveTo(11.3f, 14.8f, 12.6f, 15.2f, 13.7f, 16f)
            moveTo(20.5f, 15.5f)
            arcTo(2.4f, 2.4f, 0f, true, true, 15.7f, 15.5f)
            arcTo(2.4f, 2.4f, 0f, true, true, 20.5f, 15.5f)
            moveTo(18.1f, 11.7f); lineTo(18.1f, 13f)
            moveTo(18.1f, 18f); lineTo(18.1f, 19.3f)
            moveTo(14.5f, 15.5f); lineTo(15.6f, 15.5f)
            moveTo(20.6f, 15.5f); lineTo(21.7f, 15.5f)
        }
    }

    val AddressBook: ImageVector by lazy {
        stroked("PhAddressBook") {
            moveTo(6f, 3.8f)
            lineTo(18.2f, 3.8f)
            curveTo(19.2f, 3.8f, 20f, 4.6f, 20f, 5.6f)
            lineTo(20f, 18.4f)
            curveTo(20f, 19.4f, 19.2f, 20.2f, 18.2f, 20.2f)
            lineTo(6f, 20.2f)
            close()
            moveTo(3.8f, 8f); lineTo(6f, 8f)
            moveTo(3.8f, 12f); lineTo(6f, 12f)
            moveTo(3.8f, 16f); lineTo(6f, 16f)
            moveTo(15.2f, 10.2f)
            arcTo(2.2f, 2.2f, 0f, true, true, 10.8f, 10.2f)
            arcTo(2.2f, 2.2f, 0f, true, true, 15.2f, 10.2f)
            moveTo(9.3f, 16.5f)
            curveTo(10.1f, 15f, 11.4f, 14.2f, 13f, 14.2f)
            curveTo(14.6f, 14.2f, 15.9f, 15f, 16.7f, 16.5f)
        }
    }

    val MagnifyingGlass: ImageVector by lazy {
        stroked("PhMagnifyingGlass") {
            moveTo(17.5f, 10.8f)
            arcTo(6.7f, 6.7f, 0f, true, true, 4.1f, 10.8f)
            arcTo(6.7f, 6.7f, 0f, true, true, 17.5f, 10.8f)
            moveTo(15.7f, 15.7f)
            lineTo(20.2f, 20.2f)
        }
    }

    val GearSix: ImageVector by lazy {
        stroked("PhGearSix") {
            moveTo(15.2f, 12f)
            arcTo(3.2f, 3.2f, 0f, true, true, 8.8f, 12f)
            arcTo(3.2f, 3.2f, 0f, true, true, 15.2f, 12f)
            moveTo(12f, 3.5f); lineTo(12f, 5.8f)
            moveTo(12f, 18.2f); lineTo(12f, 20.5f)
            moveTo(4.6f, 7.8f); lineTo(6.6f, 8.9f)
            moveTo(17.4f, 15.1f); lineTo(19.4f, 16.2f)
            moveTo(19.4f, 7.8f); lineTo(17.4f, 8.9f)
            moveTo(6.6f, 15.1f); lineTo(4.6f, 16.2f)
            moveTo(18.5f, 12f)
            arcTo(6.5f, 6.5f, 0f, true, true, 5.5f, 12f)
            arcTo(6.5f, 6.5f, 0f, true, true, 18.5f, 12f)
        }
    }

    val SlidersHorizontal: ImageVector by lazy {
        stroked("PhSlidersHorizontal") {
            moveTo(4f, 7.5f); lineTo(9f, 7.5f)
            moveTo(13f, 7.5f); lineTo(20f, 7.5f)
            moveTo(13f, 7.5f)
            arcTo(2f, 2f, 0f, true, true, 9f, 7.5f)
            arcTo(2f, 2f, 0f, true, true, 13f, 7.5f)
            moveTo(4f, 16.5f); lineTo(13f, 16.5f)
            moveTo(17f, 16.5f); lineTo(20f, 16.5f)
            moveTo(17f, 16.5f)
            arcTo(2f, 2f, 0f, true, true, 13f, 16.5f)
            arcTo(2f, 2f, 0f, true, true, 17f, 16.5f)
        }
    }

    val SparkleGear: ImageVector by lazy {
        stroked("PhSparkleGear") {
            moveTo(15f, 12f)
            arcTo(3f, 3f, 0f, true, true, 9f, 12f)
            arcTo(3f, 3f, 0f, true, true, 15f, 12f)
            moveTo(19.5f, 12f)
            arcTo(7.5f, 7.5f, 0f, true, true, 4.5f, 12f)
            arcTo(7.5f, 7.5f, 0f, true, true, 19.5f, 12f)
            moveTo(12f, 2.8f); lineTo(12f, 4.5f)
            moveTo(12f, 19.5f); lineTo(12f, 21.2f)
        }
    }

    val FolderOpen: ImageVector by lazy {
        stroked("PhFolderOpen") {
            moveTo(3.5f, 18.8f)
            lineTo(3.5f, 6.2f)
            curveTo(3.5f, 5.4f, 4.1f, 4.8f, 4.9f, 4.8f)
            lineTo(9.4f, 4.8f)
            lineTo(11.3f, 7.2f)
            lineTo(18.6f, 7.2f)
            curveTo(19.4f, 7.2f, 20f, 7.8f, 20f, 8.6f)
            lineTo(20f, 10.5f)
            moveTo(3.5f, 18.8f)
            lineTo(6.1f, 11.2f)
            lineTo(20.7f, 11.2f)
            lineTo(18.1f, 18.8f)
            close()
        }
    }

    val ArrowsClockwise: ImageVector by lazy {
        stroked("PhArrowsClockwise") {
            moveTo(19.5f, 10f)
            curveTo(18.7f, 6.5f, 15.6f, 4f, 12f, 4f)
            curveTo(7.8f, 4f, 4.4f, 7.3f, 4.2f, 11.5f)
            moveTo(16.2f, 10f); lineTo(19.8f, 10f); lineTo(19.8f, 6.4f)
            moveTo(4.5f, 14f)
            curveTo(5.3f, 17.5f, 8.4f, 20f, 12f, 20f)
            curveTo(16.2f, 20f, 19.6f, 16.7f, 19.8f, 12.5f)
            moveTo(7.8f, 14f); lineTo(4.2f, 14f); lineTo(4.2f, 17.6f)
        }
    }

    val ClockCounterClockwise: ImageVector by lazy {
        stroked("PhClockCounterClockwise") {
            moveTo(4.5f, 8.5f)
            lineTo(4.5f, 4.8f)
            moveTo(4.5f, 8.5f)
            lineTo(8.2f, 8.5f)
            moveTo(4.7f, 8.5f)
            curveTo(6.1f, 5.7f, 8.9f, 4f, 12.2f, 4f)
            curveTo(16.6f, 4f, 20.2f, 7.6f, 20.2f, 12f)
            curveTo(20.2f, 16.4f, 16.6f, 20f, 12.2f, 20f)
            curveTo(8.5f, 20f, 5.4f, 17.5f, 4.5f, 14.1f)
            moveTo(12f, 8f); lineTo(12f, 12.2f); lineTo(15f, 14f)
        }
    }

    val Info: ImageVector by lazy {
        ImageVector.Builder(
            name = "PhInfo",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(21f, 12f)
                arcTo(9f, 9f, 0f, true, true, 3f, 12f)
                arcTo(9f, 9f, 0f, true, true, 21f, 12f)
                moveTo(12f, 11.4f); lineTo(12f, 16.2f)
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(13.1f, 8.1f)
                arcTo(1.1f, 1.1f, 0f, true, true, 10.9f, 8.1f)
                arcTo(1.1f, 1.1f, 0f, true, true, 13.1f, 8.1f)
            }
        }.build()
    }

    val Trash: ImageVector by lazy {
        stroked("PhTrash") {
            moveTo(4.5f, 6.5f); lineTo(19.5f, 6.5f)
            moveTo(9.2f, 6.5f); lineTo(9.2f, 4.5f); lineTo(14.8f, 4.5f); lineTo(14.8f, 6.5f)
            moveTo(6.5f, 6.5f); lineTo(7.4f, 19.2f)
            curveTo(7.5f, 19.9f, 8.1f, 20.4f, 8.8f, 20.4f)
            lineTo(15.2f, 20.4f)
            curveTo(15.9f, 20.4f, 16.5f, 19.9f, 16.6f, 19.2f)
            lineTo(17.5f, 6.5f)
            moveTo(10.2f, 10.5f); lineTo(10.2f, 16.5f)
            moveTo(13.8f, 10.5f); lineTo(13.8f, 16.5f)
        }
    }

    val PencilSimple: ImageVector by lazy {
        stroked("PhPencilSimple") {
            moveTo(4.5f, 19.5f)
            lineTo(5.6f, 15.2f)
            lineTo(16.1f, 4.7f)
            curveTo(16.8f, 4f, 17.9f, 4f, 18.6f, 4.7f)
            lineTo(19.3f, 5.4f)
            curveTo(20f, 6.1f, 20f, 7.2f, 19.3f, 7.9f)
            lineTo(8.8f, 18.4f)
            close()
            moveTo(13.8f, 7f); lineTo(17f, 10.2f)
        }
    }

    val Copy: ImageVector by lazy {
        stroked("PhCopy") {
            moveTo(9f, 9f)
            lineTo(19.2f, 9f)
            curveTo(19.7f, 9f, 20.2f, 9.5f, 20.2f, 10f)
            lineTo(20.2f, 19.2f)
            curveTo(20.2f, 19.7f, 19.7f, 20.2f, 19.2f, 20.2f)
            lineTo(9f, 20.2f)
            curveTo(8.5f, 20.2f, 8f, 19.7f, 8f, 19.2f)
            lineTo(8f, 10f)
            curveTo(8f, 9.5f, 8.5f, 9f, 9f, 9f)
            close()
            moveTo(15.8f, 9f)
            lineTo(15.8f, 5f)
            curveTo(15.8f, 4.5f, 15.3f, 4f, 14.8f, 4f)
            lineTo(5f, 4f)
            curveTo(4.5f, 4f, 4f, 4.5f, 4f, 5f)
            lineTo(4f, 14.8f)
            curveTo(4f, 15.3f, 4.5f, 15.8f, 5f, 15.8f)
            lineTo(8f, 15.8f)
        }
    }

    val DotsThreeVertical: ImageVector by lazy {
        filled("PhDotsThreeVertical") {
            val r = 1.55f
            for (y in listOf(6.2f, 12f, 17.8f)) {
                moveTo(12f + r, y)
                arcTo(r, r, 0f, true, true, 12f - r, y)
                arcTo(r, r, 0f, true, true, 12f + r, y)
            }
        }
    }

    val DotsSixVertical: ImageVector by lazy {
        filled("PhDotsSixVertical") {
            val r = 1.4f
            for (x in listOf(9f, 15f)) {
                for (y in listOf(6.5f, 12f, 17.5f)) {
                    moveTo(x + r, y)
                    arcTo(r, r, 0f, true, true, x - r, y)
                    arcTo(r, r, 0f, true, true, x + r, y)
                }
            }
        }
    }

    val Star: ImageVector by lazy {
        stroked("PhStar") {
            moveTo(12f, 3.6f)
            lineTo(14.5f, 8.7f)
            lineTo(20.1f, 9.5f)
            lineTo(16f, 13.4f)
            lineTo(17f, 19f)
            lineTo(12f, 16.4f)
            lineTo(7f, 19f)
            lineTo(8f, 13.4f)
            lineTo(3.9f, 9.5f)
            lineTo(9.5f, 8.7f)
            close()
        }
    }

    val StarFill: ImageVector by lazy {
        filled("PhStarFill") {
            moveTo(12f, 3.2f)
            lineTo(14.7f, 8.6f)
            lineTo(20.6f, 9.5f)
            lineTo(16.3f, 13.7f)
            lineTo(17.3f, 19.6f)
            lineTo(12f, 16.8f)
            lineTo(6.7f, 19.6f)
            lineTo(7.7f, 13.7f)
            lineTo(3.4f, 9.5f)
            lineTo(9.3f, 8.6f)
            close()
        }
    }

    val Stack: ImageVector by lazy {
        stroked("PhStack") {
            moveTo(12f, 4f)
            lineTo(20f, 8.5f)
            lineTo(12f, 13f)
            lineTo(4f, 8.5f)
            close()
            moveTo(4f, 12.5f); lineTo(12f, 17f); lineTo(20f, 12.5f)
            moveTo(4f, 16.5f); lineTo(12f, 21f); lineTo(20f, 16.5f)
        }
    }

    val DeviceMobile: ImageVector by lazy {
        stroked("PhDeviceMobile") {
            moveTo(8f, 3.5f)
            lineTo(16f, 3.5f)
            curveTo(17.1f, 3.5f, 18f, 4.4f, 18f, 5.5f)
            lineTo(18f, 18.5f)
            curveTo(18f, 19.6f, 17.1f, 20.5f, 16f, 20.5f)
            lineTo(8f, 20.5f)
            curveTo(6.9f, 20.5f, 6f, 19.6f, 6f, 18.5f)
            lineTo(6f, 5.5f)
            curveTo(6f, 4.4f, 6.9f, 3.5f, 8f, 3.5f)
            close()
            moveTo(10.5f, 17.5f); lineTo(13.5f, 17.5f)
        }
    }

    val Globe: ImageVector by lazy {
        stroked("PhGlobe") {
            moveTo(21f, 12f)
            arcTo(9f, 9f, 0f, true, true, 3f, 12f)
            arcTo(9f, 9f, 0f, true, true, 21f, 12f)
            moveTo(3.6f, 9.2f); lineTo(20.4f, 9.2f)
            moveTo(3.6f, 14.8f); lineTo(20.4f, 14.8f)
            moveTo(12f, 3f)
            curveTo(14.5f, 5.6f, 15.8f, 8.7f, 15.8f, 12f)
            curveTo(15.8f, 15.3f, 14.5f, 18.4f, 12f, 21f)
            curveTo(9.5f, 18.4f, 8.2f, 15.3f, 8.2f, 12f)
            curveTo(8.2f, 8.7f, 9.5f, 5.6f, 12f, 3f)
        }
    }

    val Palette: ImageVector by lazy {
        stroked("PhPalette") {
            moveTo(12f, 3.5f)
            curveTo(7.3f, 3.5f, 3.5f, 7.3f, 3.5f, 12f)
            curveTo(3.5f, 16.7f, 7.3f, 20.5f, 12f, 20.5f)
            curveTo(13.2f, 20.5f, 14.2f, 19.5f, 14.2f, 18.3f)
            curveTo(14.2f, 17.7f, 14f, 17.2f, 13.7f, 16.8f)
            curveTo(13.4f, 16.4f, 13.7f, 15.8f, 14.2f, 15.8f)
            lineTo(16.2f, 15.8f)
            curveTo(18.6f, 15.8f, 20.5f, 13.9f, 20.5f, 11.5f)
            curveTo(20.5f, 7.1f, 16.7f, 3.5f, 12f, 3.5f)
            close()
            moveTo(8f, 11f); lineTo(8.1f, 11f)
            moveTo(10.5f, 8f); lineTo(10.6f, 8f)
            moveTo(14.5f, 8.2f); lineTo(14.6f, 8.2f)
            moveTo(16.5f, 11.2f); lineTo(16.6f, 11.2f)
        }
    }

    val SimCard: ImageVector by lazy {
        stroked("PhSimCard") {
            moveTo(6.5f, 3.8f)
            lineTo(14.2f, 3.8f)
            lineTo(18.5f, 8.1f)
            lineTo(18.5f, 18.8f)
            curveTo(18.5f, 19.6f, 17.8f, 20.2f, 17f, 20.2f)
            lineTo(6.5f, 20.2f)
            curveTo(5.7f, 20.2f, 5f, 19.6f, 5f, 18.8f)
            lineTo(5f, 5.2f)
            curveTo(5f, 4.4f, 5.7f, 3.8f, 6.5f, 3.8f)
            close()
            moveTo(8.5f, 12f); lineTo(15f, 12f); lineTo(15f, 17f); lineTo(8.5f, 17f); close()
            moveTo(11.8f, 12f); lineTo(11.8f, 17f)
        }
    }


    val Eye: ImageVector by lazy {
        stroked("PhEye") {
            moveTo(2.8f, 12f)
            curveTo(4.8f, 7.8f, 8.1f, 5.8f, 12f, 5.8f)
            curveTo(15.9f, 5.8f, 19.2f, 7.8f, 21.2f, 12f)
            curveTo(19.2f, 16.2f, 15.9f, 18.2f, 12f, 18.2f)
            curveTo(8.1f, 18.2f, 4.8f, 16.2f, 2.8f, 12f)
            close()
            moveTo(14.8f, 12f)
            arcTo(2.8f, 2.8f, 0f, true, true, 9.2f, 12f)
            arcTo(2.8f, 2.8f, 0f, true, true, 14.8f, 12f)
        }
    }

    val EyeSlash: ImageVector by lazy {
        stroked("PhEyeSlash") {
            moveTo(4f, 4f); lineTo(20f, 20f)
            moveTo(9.8f, 6.2f)
            curveTo(10.5f, 5.9f, 11.2f, 5.8f, 12f, 5.8f)
            curveTo(15.9f, 5.8f, 19.2f, 7.8f, 21.2f, 12f)
            curveTo(20.5f, 13.5f, 19.5f, 14.8f, 18.4f, 15.8f)
            moveTo(6.2f, 8.2f)
            curveTo(4.8f, 9.2f, 3.6f, 10.5f, 2.8f, 12f)
            curveTo(4.8f, 16.2f, 8.1f, 18.2f, 12f, 18.2f)
            curveTo(13.5f, 18.2f, 14.9f, 17.9f, 16.1f, 17.3f)
        }
    }

    val Voicemail: ImageVector by lazy {
        stroked("PhVoicemail") {
            moveTo(9.5f, 12f)
            arcTo(3.2f, 3.2f, 0f, true, true, 3.1f, 12f)
            arcTo(3.2f, 3.2f, 0f, true, true, 9.5f, 12f)
            moveTo(20.9f, 12f)
            arcTo(3.2f, 3.2f, 0f, true, true, 14.5f, 12f)
            arcTo(3.2f, 3.2f, 0f, true, true, 20.9f, 12f)
            moveTo(6.3f, 15.2f); lineTo(17.7f, 15.2f)
        }
    }

    val Sun: ImageVector by lazy {
        stroked("PhSun") {
            moveTo(16f, 12f)
            arcTo(4f, 4f, 0f, true, true, 8f, 12f)
            arcTo(4f, 4f, 0f, true, true, 16f, 12f)
            moveTo(12f, 3.2f); lineTo(12f, 5.2f)
            moveTo(12f, 18.8f); lineTo(12f, 20.8f)
            moveTo(3.2f, 12f); lineTo(5.2f, 12f)
            moveTo(18.8f, 12f); lineTo(20.8f, 12f)
            moveTo(5.8f, 5.8f); lineTo(7.2f, 7.2f)
            moveTo(16.8f, 16.8f); lineTo(18.2f, 18.2f)
            moveTo(18.2f, 5.8f); lineTo(16.8f, 7.2f)
            moveTo(7.2f, 16.8f); lineTo(5.8f, 18.2f)
        }
    }

    val Moon: ImageVector by lazy {
        stroked("PhMoon") {
            moveTo(19.8f, 14.4f)
            curveTo(18.7f, 14.9f, 17.4f, 15.2f, 16.1f, 15.2f)
            curveTo(11.6f, 15.2f, 8.8f, 11.7f, 8.8f, 7.9f)
            curveTo(8.8f, 6.6f, 9.1f, 5.3f, 9.6f, 4.2f)
            curveTo(6.1f, 5.2f, 3.8f, 8.4f, 3.8f, 12.1f)
            curveTo(3.8f, 16.6f, 7.4f, 20.2f, 11.9f, 20.2f)
            curveTo(15.6f, 20.2f, 18.8f, 17.9f, 19.8f, 14.4f)
            close()
        }
    }

    val CircleHalf: ImageVector by lazy {
        stroked("PhCircleHalf") {
            moveTo(20.5f, 12f)
            arcTo(8.5f, 8.5f, 0f, true, true, 3.5f, 12f)
            arcTo(8.5f, 8.5f, 0f, true, true, 20.5f, 12f)
            moveTo(12f, 3.5f); lineTo(12f, 20.5f)
            moveTo(12f, 7.5f); lineTo(18.8f, 7.5f)
            moveTo(12f, 12f); lineTo(20.4f, 12f)
            moveTo(12f, 16.5f); lineTo(18.8f, 16.5f)
        }
    }

    val ShareNetwork: ImageVector by lazy {
        stroked("PhShareNetwork") {
            // Left node (6, 12), r=2.5
            moveTo(8.5f, 12f)
            arcTo(2.5f, 2.5f, 0f, true, true, 3.5f, 12f)
            arcTo(2.5f, 2.5f, 0f, true, true, 8.5f, 12f)
            // Top-right node (17.5, 6), r=2.5
            moveTo(20f, 6f)
            arcTo(2.5f, 2.5f, 0f, true, true, 15f, 6f)
            arcTo(2.5f, 2.5f, 0f, true, true, 20f, 6f)
            // Bottom-right node (17.5, 18), r=2.5
            moveTo(20f, 18f)
            arcTo(2.5f, 2.5f, 0f, true, true, 15f, 18f)
            arcTo(2.5f, 2.5f, 0f, true, true, 20f, 18f)
            // Connecting segments
            moveTo(8.2f, 10.8f); lineTo(15.3f, 7.2f)
            moveTo(8.2f, 13.2f); lineTo(15.3f, 16.8f)
        }
    }

    val Prohibit: ImageVector by lazy {
        stroked("PhProhibit") {
            moveTo(20.5f, 12f)
            arcTo(8.5f, 8.5f, 0f, true, true, 3.5f, 12f)
            arcTo(8.5f, 8.5f, 0f, true, true, 20.5f, 12f)
            moveTo(6.1f, 6.1f); lineTo(17.9f, 17.9f)
        }
    }

    val ShieldCheck: ImageVector by lazy {
        stroked("PhShieldCheck") {
            moveTo(12f, 3f)
            lineTo(4.5f, 6f)
            verticalLineTo(11.5f)
            curveTo(4.5f, 16.2f, 7.7f, 19.9f, 12f, 21f)
            curveTo(16.3f, 19.9f, 19.5f, 16.2f, 19.5f, 11.5f)
            verticalLineTo(6f)
            close()
            moveTo(9f, 12.2f); lineTo(11.1f, 14.3f); lineTo(15.2f, 10.2f)
        }
    }

    val Lock: ImageVector by lazy {
        stroked("PhLock") {
            moveTo(7f, 11f); lineTo(17f, 11f)
            curveTo(18.1f, 11f, 19f, 11.9f, 19f, 13f)
            verticalLineTo(18.5f)
            curveTo(19f, 19.6f, 18.1f, 20.5f, 17f, 20.5f)
            lineTo(7f, 20.5f)
            curveTo(5.9f, 20.5f, 5f, 19.6f, 5f, 18.5f)
            verticalLineTo(13f)
            curveTo(5f, 11.9f, 5.9f, 11f, 7f, 11f)
            close()
            moveTo(8.5f, 11f); verticalLineTo(8f)
            arcTo(3.5f, 3.5f, 0f, true, true, 15.5f, 8f)
            verticalLineTo(11f)
        }
    }

    val TelegramLogo: ImageVector by lazy {
        stroked("PhTelegramLogo") {
            moveTo(20.6f, 4.4f)
            lineTo(3.4f, 11.1f)
            curveTo(2.7f, 11.4f, 2.7f, 12.4f, 3.4f, 12.7f)
            lineTo(8.2f, 14.3f)
            lineTo(10.0f, 19.4f)
            curveTo(10.3f, 20.1f, 11.2f, 20.2f, 11.7f, 19.7f)
            lineTo(14.3f, 16.9f)
            lineTo(17.9f, 19.6f)
            curveTo(18.5f, 20.0f, 19.3f, 19.7f, 19.5f, 19.0f)
            lineTo(21.6f, 5.4f)
            curveTo(21.7f, 4.6f, 21.2f, 4.1f, 20.6f, 4.4f)
            close()
            moveTo(8.2f, 14.3f)
            lineTo(17.8f, 7.6f)
            moveTo(10.6f, 19.4f)
            lineTo(11.4f, 15.1f)
            lineTo(14.3f, 16.9f)
        }
    }

    val ChartBar: ImageVector by lazy {
        stroked("PhChartBar") {
            // Baseline
            moveTo(3.5f, 19.5f)
            lineTo(20.5f, 19.5f)
            // Left bar
            moveTo(5.5f, 19.5f)
            verticalLineTo(12.5f)
            lineTo(9.5f, 12.5f)
            verticalLineTo(19.5f)
            // Middle bar
            moveTo(10f, 19.5f)
            verticalLineTo(8.5f)
            lineTo(14f, 8.5f)
            verticalLineTo(19.5f)
            // Right tallest bar
            moveTo(14.5f, 19.5f)
            verticalLineTo(4.5f)
            lineTo(18.5f, 4.5f)
            verticalLineTo(19.5f)
        }
    }

    val MinimizeWindow: ImageVector by lazy {
        stroked("PhMinimizeWindow") {
            // Outer screen frame
            moveTo(5.5f, 4.5f)
            lineTo(18.5f, 4.5f)
            curveTo(19.6f, 4.5f, 20.5f, 5.4f, 20.5f, 6.5f)
            verticalLineTo(17.5f)
            curveTo(20.5f, 18.6f, 19.6f, 19.5f, 18.5f, 19.5f)
            lineTo(5.5f, 19.5f)
            curveTo(4.4f, 19.5f, 3.5f, 18.6f, 3.5f, 17.5f)
            verticalLineTo(6.5f)
            curveTo(3.5f, 5.4f, 4.4f, 4.5f, 5.5f, 4.5f)
            close()
            // Top compact floating pill window inside screen
            moveTo(7.5f, 7.5f)
            lineTo(16.5f, 7.5f)
            curveTo(17.1f, 7.5f, 17.5f, 7.9f, 17.5f, 8.5f)
            verticalLineTo(10.5f)
            curveTo(17.5f, 11.1f, 17.1f, 11.5f, 16.5f, 11.5f)
            lineTo(7.5f, 11.5f)
            curveTo(6.9f, 11.5f, 6.5f, 11.1f, 6.5f, 10.5f)
            verticalLineTo(8.5f)
            curveTo(6.5f, 7.9f, 6.9f, 7.5f, 7.5f, 7.5f)
            close()
            // Upward-compact minimize indicator chevron below pill
            moveTo(10f, 16f)
            lineTo(12f, 14f)
            lineTo(14f, 16f)
        }
    }

    val Wallet: ImageVector by lazy {
        stroked("PhWallet") {
            moveTo(4f, 6.5f)
            lineTo(18f, 6.5f)
            curveTo(19.1f, 6.5f, 20f, 7.4f, 20f, 8.5f)
            verticalLineTo(17.5f)
            curveTo(20f, 18.6f, 19.1f, 19.5f, 18f, 19.5f)
            lineTo(5.5f, 19.5f)
            curveTo(4.4f, 19.5f, 3.5f, 18.6f, 3.5f, 17.5f)
            verticalLineTo(6.5f)
            close()
            moveTo(3.5f, 6.5f)
            curveTo(3.5f, 5.4f, 4.4f, 4.5f, 5.5f, 4.5f)
            lineTo(17f, 4.5f)
            moveTo(15.5f, 11.5f)
            lineTo(20f, 11.5f)
            verticalLineTo(14.5f)
            lineTo(15.5f, 14.5f)
            curveTo(14.7f, 14.5f, 14f, 13.8f, 14f, 13f)
            curveTo(14f, 12.2f, 14.7f, 11.5f, 15.5f, 11.5f)
            close()
        }
    }

    val Note: ImageVector by lazy {
        stroked("PhNote") {
            // Rounded square note sheet with folded bottom-right corner & text lines
            moveTo(5.5f, 3.75f)
            lineTo(18.5f, 3.75f)
            curveTo(19.47f, 3.75f, 20.25f, 4.53f, 20.25f, 5.5f)
            lineTo(20.25f, 14.75f)
            lineTo(14.75f, 20.25f)
            lineTo(5.5f, 20.25f)
            curveTo(4.53f, 20.25f, 3.75f, 19.47f, 3.75f, 18.5f)
            lineTo(3.75f, 5.5f)
            curveTo(3.75f, 4.53f, 4.53f, 3.75f, 5.5f, 3.75f)
            close()
            moveTo(14.75f, 20.25f)
            lineTo(14.75f, 14.75f)
            lineTo(20.25f, 14.75f)
            moveTo(7.75f, 8.75f)
            lineTo(16.25f, 8.75f)
            moveTo(7.75f, 12.25f)
            lineTo(13.25f, 12.25f)
        }
    }

    val CalendarClock: ImageVector by lazy {
        stroked("PhCalendarClock") {
            // Calendar top frame with pins + small clock hands inside
            moveTo(5.5f, 5.25f)
            lineTo(18.5f, 5.25f)
            curveTo(19.47f, 5.25f, 20.25f, 6.03f, 20.25f, 7f)
            lineTo(20.25f, 18.5f)
            curveTo(20.25f, 19.47f, 19.47f, 20.25f, 18.5f, 20.25f)
            lineTo(5.5f, 20.25f)
            curveTo(4.53f, 20.25f, 3.75f, 19.47f, 3.75f, 18.5f)
            lineTo(3.75f, 7f)
            curveTo(3.75f, 6.03f, 4.53f, 5.25f, 5.5f, 5.25f)
            close()
            moveTo(8f, 3.25f)
            lineTo(8f, 6.5f)
            moveTo(16f, 3.25f)
            lineTo(16f, 6.5f)
            moveTo(3.75f, 9.25f)
            lineTo(20.25f, 9.25f)
            moveTo(12f, 12.25f)
            lineTo(12f, 15.25f)
            lineTo(14.5f, 16.5f)
        }
    }

    val ArrowCircleDown: ImageVector by lazy {
        stroked("PhArrowCircleDown") {
            // Outer circle + crisp downward update arrow
            moveTo(12f, 3.25f)
            curveTo(16.83f, 3.25f, 20.75f, 7.17f, 20.75f, 12f)
            curveTo(20.75f, 16.83f, 16.83f, 20.75f, 12f, 20.75f)
            curveTo(7.17f, 20.75f, 3.25f, 16.83f, 3.25f, 12f)
            curveTo(3.25f, 7.17f, 7.17f, 3.25f, 12f, 3.25f)
            close()
            moveTo(12f, 7.75f)
            lineTo(12f, 15.75f)
            moveTo(8.75f, 12.75f)
            lineTo(12f, 16f)
            lineTo(15.25f, 12.75f)
        }
    }

    val DownloadSimple: ImageVector by lazy {
        stroked("PhDownloadSimple") {
            moveTo(12f, 4f)
            lineTo(12f, 14.5f)
            moveTo(8.25f, 11f)
            lineTo(12f, 14.75f)
            lineTo(15.75f, 11f)
            moveTo(4.25f, 15.75f)
            lineTo(4.25f, 18.25f)
            curveTo(4.25f, 19.08f, 4.92f, 19.75f, 5.75f, 19.75f)
            lineTo(18.25f, 19.75f)
            curveTo(19.08f, 19.75f, 19.75f, 19.08f, 19.75f, 18.25f)
            lineTo(19.75f, 15.75f)
        }
    }

    /**
     * SIM card outline with crisp Wi-Fi signal arcs nested inside for Compact SIP call-log badges.
     */
    val SimWifi: ImageVector by lazy {
        ImageVector.Builder(
            name = "PhSimWifi",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6.5f, 3.8f)
                lineTo(14.2f, 3.8f)
                lineTo(18.5f, 8.1f)
                lineTo(18.5f, 18.8f)
                curveTo(18.5f, 19.6f, 17.8f, 20.2f, 17f, 20.2f)
                lineTo(6.5f, 20.2f)
                curveTo(5.7f, 20.2f, 5f, 19.6f, 5f, 18.8f)
                lineTo(5f, 5.2f)
                curveTo(5f, 4.4f, 5.7f, 3.8f, 6.5f, 3.8f)
                close()
                // Outer Wi-Fi arc
                moveTo(7.8f, 12.9f)
                curveTo(9.9f, 10.7f, 13.6f, 10.7f, 15.7f, 12.9f)
                // Inner Wi-Fi arc
                moveTo(9.6f, 14.9f)
                curveTo(10.8f, 13.6f, 12.7f, 13.6f, 13.9f, 14.9f)
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(12.8f, 17.0f)
                arcTo(1.05f, 1.05f, 0f, true, true, 10.7f, 17.0f)
                arcTo(1.05f, 1.05f, 0f, true, true, 12.8f, 17.0f)
            }
        }.build()
    }

    /**
     * Rounded screen frame with bottom floating pill bar to represent Navigation layout settings.
     */
    val LayoutBottom: ImageVector by lazy {
        stroked("PhLayoutBottom") {
            moveTo(6.5f, 3.8f)
            lineTo(17.5f, 3.8f)
            curveTo(19f, 3.8f, 20.2f, 5f, 20.2f, 6.5f)
            verticalLineTo(17.5f)
            curveTo(20.2f, 19f, 19f, 20.2f, 17.5f, 20.2f)
            lineTo(6.5f, 20.2f)
            curveTo(5f, 20.2f, 3.8f, 19f, 3.8f, 17.5f)
            verticalLineTo(6.5f)
            curveTo(3.8f, 5f, 5f, 3.8f, 6.5f, 3.8f)
            close()
            // Bottom-left dialpad dot + pill bar
            moveTo(7.4f, 16.2f)
            lineTo(7.5f, 16.2f)
            moveTo(10.5f, 16.2f)
            lineTo(16.6f, 16.2f)
        }
    }

    /**
     * Compact list rows glyph representing Recent calls screen information settings.
     */
    val RowsCompact: ImageVector by lazy {
        stroked("PhRowsCompact") {
            moveTo(4f, 7f)
            lineTo(20f, 7f)
            moveTo(4f, 12f)
            lineTo(15f, 12f)
            moveTo(4f, 17f)
            lineTo(18f, 17f)
        }
    }
}

