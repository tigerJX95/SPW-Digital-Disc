@file:JvmName("SaltControls")

package io.github.tigerjx95.spwcdprobe

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moriafly.salt.ui.BasicButton
import com.moriafly.salt.ui.ButtonAppearance
import com.moriafly.salt.ui.ButtonDefaults
import com.moriafly.salt.ui.ControlSize
import com.moriafly.salt.ui.Icon
import com.moriafly.salt.ui.Text
import com.moriafly.salt.ui.icons.SaltIcons
import com.moriafly.salt.ui.icons.ArrowBack

fun glyphSize(size: Float): Modifier = Modifier.size(size.dp)

@Composable
fun button(modifier: Modifier, onClick: () -> Unit, enabled: Boolean, content: @Composable () -> Unit) {
    BasicButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        size = ControlSize.Small,
        colors = ButtonDefaults.colors(appearance = ButtonAppearance.Plain),
        contentPadding = PaddingValues(0.dp)
    ) {
        content()
    }
}

@Composable
fun icon(asset: ImageVector?, size: Float, enabled: Boolean) {
    Icon(
        imageVector = asset ?: SaltIcons.ArrowBack,
        contentDescription = null,
        modifier = Modifier.size(size.dp),
        tint = if (enabled) Color(0xfff1f5fa) else Color(0xff71808e)
    )
}

enum class SheetInk(val dark: Boolean, val guarded: Boolean) {
    DEFAULT(false, false), LIGHT(false, false), DARK(true, false),
    LIGHT_GUARDED(false, true), DARK_GUARDED(true, true)
}

@Composable
fun hint(modifier: Modifier, label: String, size: Float, alignRight: Boolean, ink: SheetInk) {
    Box(modifier, contentAlignment = if (alignRight) Alignment.CenterEnd else Alignment.CenterStart) {
        // Protect only the measured glyph run when it crosses printing on the scan.
        // Painting outside the text bounds keeps the original alignment and hit area.
        val protection = if (!ink.guarded) Modifier else Modifier.drawBehind {
            val h = this.size.height
            val pad = h * .24f
            drawRoundRect(
                color = if (ink.dark) Color(0xd9ffffff) else Color(0xd9000000),
                topLeft = Offset(-pad, -h * .05f),
                size = Size(this.size.width + 2 * pad, h * 1.10f),
                cornerRadius = CornerRadius(pad)
            )
        }
        Text(
            text = label,
            modifier = protection,
            color = if (ink.dark) Color.Black else Color.White,
            fontSize = size.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            style = TextStyle(shadow = if (ink == SheetInk.DEFAULT)
                Shadow(Color(0xac080c10), Offset(0f, 1f), 2f) else null)
        )
    }
}


// Keep the glyphs in the lid's local coordinates, including the last cached frame.
class SheetIcons(
    private val cover: Painter,
    private val tracks: Painter,
    private val back: Painter,
    private val returnArrow: Painter
) {
    private val booklet = ColorFilter.tint(Color(0xfff1f5fa))
    private val light = ColorFilter.tint(Color.White)
    private val dark = ColorFilter.tint(Color.Black)

    fun draw(scope: DrawScope, x: Float, y: Float, size: Float, rear: Boolean, selected: Boolean, ink: SheetInk) {
        val painter = when {
            rear && selected -> returnArrow
            rear -> back
            selected -> tracks
            else -> cover
        }
        scope.translate(x - size / 2, y - size / 2) {
            val bounds = Size(size, size)
            if (ink.guarded) {
                // Keep the icon frameless. Trace its contour only on busy backgrounds.
                val edge = if (ink.dark) light else dark
                val d = (size * .036f).coerceIn(.75f, 2f)
                translate(-d, 0f) { with(painter) { draw(bounds, alpha = .9f, colorFilter = edge) } }
                translate(d, 0f) { with(painter) { draw(bounds, alpha = .9f, colorFilter = edge) } }
                translate(0f, -d) { with(painter) { draw(bounds, alpha = .9f, colorFilter = edge) } }
                translate(0f, d) { with(painter) { draw(bounds, alpha = .9f, colorFilter = edge) } }
            }
            val tint = when {
                ink == SheetInk.DEFAULT -> booklet
                ink.dark -> dark
                else -> light
            }
            with(painter) { draw(bounds, colorFilter = tint) }
        }
    }
}

@Composable
fun sheetIcons(cover: ImageVector, tracks: ImageVector, back: ImageVector): SheetIcons =
    SheetIcons(
        rememberVectorPainter(cover),
        rememberVectorPainter(tracks),
        rememberVectorPainter(back),
        rememberVectorPainter(SaltIcons.ArrowBack)
    )
