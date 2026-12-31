@file:JvmName("BookletPagePicker")

package io.github.tigerjx95.spwcdprobe

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.function.IntConsumer

private const val COLS = 4
private const val GROUP = COLS * 4
private val ink = Color(0xffe9f1fa)
private val gold = Color(0xffffdfa3)
private val panel = Color(0xfa172330)

// Reuse the paper and footer bounds from the case. No popup window, images,
// hidden page controls or separate clock are needed for navigation.
@Composable
fun pagePicker(paper: Modifier, number: Modifier, page: Any, current: Int, target: Int,
               count: Int, unavailable: Int, side: Float, choose: IntConsumer) {
    if (count < 2) return
    var start by remember(page, target, count, unavailable) { mutableStateOf(-1) }
    var warning by remember(page, target, count, unavailable) { mutableStateOf(unavailable >= 0) }
    val open = start >= 0
    val radius = RoundedCornerShape((side * .017f).dp)
    val pad = (side * .014f).dp
    val style = TextStyle(fontSize = with(LocalDensity.current) { (side * .035f).dp.toSp() },
        fontWeight = FontWeight.Medium, color = ink)

    // The renderer already prints the page number. Add a small disclosure
    // mark beyond the digits, including room for the loading ellipsis.
    Spacer(number.action("跳转内页", radius, if (open) Color(0x28ffffff) else Color.Transparent) {
        warning = false
        start = if (open) -1 else target / GROUP * GROUP
    }.drawBehind {
        val x = size.width * .92f
        val d = size.height * .13f
        val y = size.height * .5f
        val a = if (open) d * .55f else -d * .55f
        for (sign in intArrayOf(-1, 1)) {
            drawLine(if (open) gold else ink, Offset(x + sign * d, y - a), Offset(x, y + a), d * .34f)
        }
    })

    if (!open && !warning) return
    // A sibling above the reading surface consumes dismissals without
    // closing the case. The rest of the footer remains independent.
    Box(if (open) paper.clickable(interactionSource = null, indication = null,
        onClickLabel = "收起页码", onClick = { start = -1 }) else paper,
        contentAlignment = Alignment.BottomStart) {
        val card = Modifier.padding(start = pad, bottom = pad).background(panel, radius)
            .border(1.dp, Color(0x425f8cb9), radius).padding(pad)
        if (warning) {
            BasicText("第 ${unavailable + 1} 页无法读取", modifier = card
                .action("关闭提示", radius, Color.Transparent) { warning = false }.padding(pad),
                style = style.copy(color = gold))
            return@Box
        }
        val cell = (side * .123f).dp
        val height = (side * .087f).dp
        val columns = minOf(count, COLS)
        val rows = (minOf(count, GROUP) + COLS - 1) / COLS
        val end = minOf(start + GROUP, count)
        Column(card) {
            if (count > GROUP) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    for (step in -1..1) {
                        val enabled = if (step < 0) start > 0 else step > 0 && end < count
                        val title = when (step) {
                            -1 -> "‹"
                            1 -> "›"
                            else -> "${start + 1} – $end"
                        }
                        val area = Modifier.size(if (step == 0) cell * 2 else cell, height)
                        val nav = if (!enabled) area else area.action(
                            if (step < 0) "上一组页码" else "下一组页码", radius, Color.Transparent
                        ) { start += step * GROUP }
                        Box(nav, contentAlignment = Alignment.Center) {
                            BasicText(title, style = style.copy(
                                color = if (step == 0) ink else if (enabled) gold else Color(0xff738295),
                                fontSize = style.fontSize * if (step == 0) .85f else 1.45f))
                        }
                    }
                }
            }
            repeat(rows) { row ->
                Row {
                    repeat(columns) { col ->
                        val index = start + row * COLS + col
                        val area = Modifier.size(cell, height).padding((side * .005f).dp)
                        if (index >= end) {
                            Spacer(area)
                        } else {
                            val fill = when (index) {
                                current -> gold
                                target -> Color(0xff346185)
                                else -> Color(0xff2a3a4c)
                            }
                            Box(area.action("第 ${index + 1} 页", radius, fill) {
                                start = -1
                                choose.accept(index)
                            }, contentAlignment = Alignment.Center) {
                                BasicText((index + 1).toString(), style = style.copy(
                                    color = if (index == current) panel else ink), maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Modifier.action(label: String, shape: RoundedCornerShape, fill: Color, click: () -> Unit): Modifier {
    var over by remember { mutableStateOf(false) }
    val base = observeHover(this, { over = true }, { over = true }, { over = false })
        .background(fill, shape).pointerHoverIcon(PointerIcon.Hand)
    return (if (over) base.background(Color(0x20ffffff), shape) else base)
        .clickable(interactionSource = null, indication = null, onClickLabel = label, onClick = click)
}
