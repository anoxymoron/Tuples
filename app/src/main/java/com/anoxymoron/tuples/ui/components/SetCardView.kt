package com.anoxymoron.tuples.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anoxymoron.tuples.core.Card
import com.anoxymoron.tuples.core.CardColor
import com.anoxymoron.tuples.core.CardCount
import com.anoxymoron.tuples.core.CardShading
import com.anoxymoron.tuples.core.CardShape
import com.anoxymoron.tuples.ui.theme.TuplesColors
import com.anoxymoron.tuples.ui.theme.TuplesTheme

@Composable
fun SetCardView(
    card: Card,
    isSelected: Boolean,
    selectionAccentColor: Color,
    isInteractive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isFaceDown: Boolean = false,
) {
    val flipRotation by animateFloatAsState(
        targetValue = if (isFaceDown) 180f else 0f,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "cardFlip",
    )
    val showBack = flipRotation > 90f

    val effectiveSelected = isSelected && !isFaceDown
    val scale by animateFloatAsState(
        targetValue = if (effectiveSelected) 0.95f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 500f),
        label = "cardScale",
    )
    val borderColor by animateColorAsState(
        targetValue = if (effectiveSelected) selectionAccentColor else TuplesColors.CardBorder,
        label = "cardBorderColor",
    )
    val borderWidth by animateDpAsState(
        targetValue = if (effectiveSelected) 3.5.dp else 1.dp,
        label = "cardBorderWidth",
    )
    val elevation by animateDpAsState(
        targetValue = if (effectiveSelected) 10.dp else 3.dp,
        label = "cardElevation",
    )

    val cardShape = RoundedCornerShape(12.dp)
    val description = if (isFaceDown) {
        "Face-down card"
    } else {
        "${card.count.value} ${card.color.name.lowercase()} " +
            "${card.shading.name.lowercase()} ${card.shape.name.lowercase()}"
    }

    Surface(
        modifier = modifier
            .graphicsLayer {
                rotationY = flipRotation
                cameraDistance = 12f * density
                scaleX = scale
                scaleY = scale
            }
            .semantics {
                contentDescription = description
                selected = effectiveSelected
            }
            .clickable(
                enabled = isInteractive && !isFaceDown,
                role = Role.Button,
                onClick = onClick,
            ),
        shape = cardShape,
        color = TuplesColors.CardBackground,
        shadowElevation = elevation,
        border = BorderStroke(borderWidth, borderColor),
    ) {
        if (showBack) {
            SetCardBackContent(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationY = 180f },
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (effectiveSelected) selectionAccentColor.copy(alpha = 0.10f) else Color.Transparent
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                SetCardSymbolsCanvas(
                    card = card,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/**
 * Classic Set-inspired card back with ivory margin, royal violet/indigo patterned field,
 * tri-color geometric diamond/oval/squiggle accents, and a centered TUPLES emblem.
 */
@Composable
private fun SetCardBackContent(
    modifier: Modifier = Modifier,
) {
    val innerShape = RoundedCornerShape(8.dp)
    Box(
        modifier = modifier
            .padding(5.dp)
            .clip(innerShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF3A1F6E),
                        Color(0xFF28164D),
                        Color(0xFF1D1039),
                    )
                )
            )
            .border(
                width = 1.dp,
                color = Color(0x99E5D5B0),
                shape = innerShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            // Subtle woven diagonal diamond lattice
            val step = (w / 5f).coerceAtLeast(16f)
            val latticeColor = Color.White.copy(alpha = 0.065f)
            var offset = -h
            while (offset < w + h) {
                drawLine(
                    color = latticeColor,
                    start = Offset(offset, 0f),
                    end = Offset(offset + h, h),
                    strokeWidth = 1.2f,
                )
                drawLine(
                    color = latticeColor,
                    start = Offset(offset, h),
                    end = Offset(offset + h, 0f),
                    strokeWidth = 1.2f,
                )
                offset += step
            }

            // Classic Set-inspired angled center diamond crest with vibrant tri-color trim
            val cx = w / 2f
            val cy = h / 2f
            val rx = w * 0.40f
            val ry = (h * 0.25f).coerceAtMost(w * 0.34f)

            val crestPath = Path().apply {
                moveTo(cx, cy - ry)
                lineTo(cx + rx, cy)
                lineTo(cx, cy + ry)
                lineTo(cx - rx, cy)
                close()
            }
            drawPath(path = crestPath, color = Color(0xFFFCFBF6))
            drawPath(
                path = crestPath,
                color = Color(0xFFD92B3A),
                style = Stroke(width = 3.2f, join = StrokeJoin.Round),
            )

            // Symmetric mini tri-color Set shapes at top and bottom
            val miniH = (h * 0.085f).coerceIn(7f, 14f)
            val miniW = miniH * 1.9f
            val miniGap = miniW * 0.26f
            val groupW = 3 * miniW + 2 * miniGap
            val startX = cx - groupW / 2f

            val topY = (h * 0.14f) - miniH / 2f
            val bottomY = (h * 0.86f) - miniH / 2f

            listOf(topY, bottomY).forEach { rowY ->
                val ovalBounds = Rect(startX, rowY, startX + miniW, rowY + miniH)
                val diamondBounds = Rect(
                    startX + miniW + miniGap,
                    rowY,
                    startX + 2 * miniW + miniGap,
                    rowY + miniH,
                )
                val squiggleBounds = Rect(
                    startX + 2 * (miniW + miniGap),
                    rowY,
                    startX + 3 * miniW + 2 * miniGap,
                    rowY + miniH,
                )
                drawSetSymbol(
                    shape = CardShape.OVAL,
                    shading = CardShading.SOLID,
                    color = Color(0xFFEF4756),
                    bounds = ovalBounds,
                    strokeWidth = 1.8f,
                )
                drawSetSymbol(
                    shape = CardShape.DIAMOND,
                    shading = CardShading.SOLID,
                    color = Color(0xFF28B86B),
                    bounds = diamondBounds,
                    strokeWidth = 1.8f,
                )
                drawSetSymbol(
                    shape = CardShape.SQUIGGLE,
                    shading = CardShading.OPEN,
                    color = Color(0xFFC4A1FF),
                    bounds = squiggleBounds,
                    strokeWidth = 1.8f,
                )
            }
        }

        // Bold classic Set-inspired center wordmark inside the diamond crest
        Text(
            text = "TUPLES",
            color = Color(0xFF28164D),
            fontSize = 11.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.sp,
            maxLines = 1,
        )
    }
}

@Composable
fun EmptyCardSlot(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .border(
                width = 1.dp,
                color = TuplesColors.EmptySlotBorder,
                shape = RoundedCornerShape(12.dp),
            )
    )
}

@Composable
private fun SetCardSymbolsCanvas(
    card: Card,
    modifier: Modifier = Modifier,
) {
    val inkColor = when (card.color) {
        CardColor.RED -> TuplesColors.SetRed
        CardColor.GREEN -> TuplesColors.SetGreen
        CardColor.PURPLE -> TuplesColors.SetPurple
    }

    Canvas(modifier = modifier) {
        val count = card.count.value
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Fit up to 3 horizontally-oriented shapes stacked vertically with balanced breathing room
        val maxSymbolHeight = (h * 0.255f).coerceAtMost(w * 0.36f)
        val symbolWidth = (maxSymbolHeight * 2.25f).coerceAtMost(w * 0.84f)
        val symbolHeight = (symbolWidth / 2.25f).coerceAtMost(maxSymbolHeight)
        val gap = (symbolHeight * 0.36f).coerceAtMost((h - count * symbolHeight) / (count + 1).coerceAtLeast(1))

        val totalGroupHeight = count * symbolHeight + (count - 1) * gap
        val startTop = (h - totalGroupHeight) / 2f
        val left = (w - symbolWidth) / 2f

        val strokeWidth = (symbolHeight * 0.105f).coerceIn(2.2f, 5.5f)

        for (index in 0 until count) {
            val top = startTop + index * (symbolHeight + gap)
            val bounds = Rect(
                left = left,
                top = top,
                right = left + symbolWidth,
                bottom = top + symbolHeight,
            )
            drawSetSymbol(
                shape = card.shape,
                shading = card.shading,
                color = inkColor,
                bounds = bounds,
                strokeWidth = strokeWidth,
            )
        }
    }
}

private fun DrawScope.drawSetSymbol(
    shape: CardShape,
    shading: CardShading,
    color: Color,
    bounds: Rect,
    strokeWidth: Float,
) {
    val path = when (shape) {
        CardShape.OVAL -> buildOvalPath(bounds)
        CardShape.DIAMOND -> buildDiamondPath(bounds)
        CardShape.SQUIGGLE -> buildSquigglePath(bounds)
    }

    when (shading) {
        CardShading.SOLID -> {
            drawPath(path = path, color = color)
        }

        CardShading.STRIPED -> {
            clipPath(path) {
                val stripeCount = 11
                val step = bounds.width / stripeCount
                val stripeStroke = (step * 0.34f).coerceAtLeast(1.6f)
                var x = bounds.left + step * 0.5f
                while (x < bounds.right) {
                    drawLine(
                        color = color,
                        start = Offset(x, bounds.top - strokeWidth),
                        end = Offset(x, bounds.bottom + strokeWidth),
                        strokeWidth = stripeStroke,
                    )
                    x += step
                }
            }
            drawPath(
                path = path,
                color = color,
                style = Stroke(
                    width = strokeWidth,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }

        CardShading.OPEN -> {
            drawPath(
                path = path,
                color = color,
                style = Stroke(
                    width = strokeWidth,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    }
}

private fun buildOvalPath(bounds: Rect): Path {
    val radius = bounds.height / 2f
    return Path().apply {
        addRoundRect(
            RoundRect(
                rect = bounds,
                cornerRadius = CornerRadius(radius, radius),
            )
        )
    }
}

private fun buildDiamondPath(bounds: Rect): Path {
    val cx = bounds.center.x
    val cy = bounds.center.y
    return Path().apply {
        moveTo(cx, bounds.top)
        lineTo(bounds.right, cy)
        lineTo(cx, bounds.bottom)
        lineTo(bounds.left, cy)
        close()
    }
}

/**
 * Exact 180-degree rotationally symmetric classic Set squiggle so players
 * viewing from the top (upside-down) see the identical shape.
 */
private fun buildSquigglePath(bounds: Rect): Path {
    fun px(nx: Float): Float = bounds.left + nx * bounds.width
    fun py(ny: Float): Float = bounds.top + ny * bounds.height

    return Path().apply {
        // Left tip
        moveTo(px(0.05f), py(0.56f))
        // Upper-left crest to center waist
        cubicTo(
            px(0.03f), py(0.20f),
            px(0.30f), py(0.04f),
            px(0.50f), py(0.24f),
        )
        // Center waist up into upper-right tip
        cubicTo(
            px(0.70f), py(0.44f),
            px(0.93f), py(0.08f),
            px(0.95f), py(0.44f),
        )
        // Exact 180-degree reflection: lower-right belly to center waist
        cubicTo(
            px(0.97f), py(0.80f),
            px(0.70f), py(0.96f),
            px(0.50f), py(0.76f),
        )
        // Exact 180-degree reflection: center waist back to left tip
        cubicTo(
            px(0.30f), py(0.56f),
            px(0.07f), py(0.92f),
            px(0.05f), py(0.56f),
        )
        close()
    }
}

@Preview(name = "Set Card Gallery & Card Back")
@Composable
fun SetCardGalleryPreview() {
    TuplesTheme {
        val sampleCards = listOf(
            Card(0, CardShape.OVAL, CardColor.RED, CardShading.SOLID, CardCount.ONE),
            Card(1, CardShape.DIAMOND, CardColor.GREEN, CardShading.STRIPED, CardCount.TWO),
            Card(2, CardShape.SQUIGGLE, CardColor.PURPLE, CardShading.OPEN, CardCount.THREE),
            Card(3, CardShape.SQUIGGLE, CardColor.RED, CardShading.STRIPED, CardCount.THREE),
            Card(4, CardShape.DIAMOND, CardColor.PURPLE, CardShading.SOLID, CardCount.TWO),
            Card(5, CardShape.OVAL, CardColor.GREEN, CardShading.OPEN, CardCount.THREE),
        )
        Column(
            modifier = Modifier
                .background(TuplesColors.TableBackground)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            sampleCards.chunked(3).forEachIndexed { rowIdx, rowCards ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rowCards.forEachIndexed { colIdx, card ->
                        SetCardView(
                            card = card,
                            isSelected = rowIdx == 0 && colIdx == 1,
                            selectionAccentColor = TuplesColors.PlayerAccents[0],
                            isInteractive = true,
                            isFaceDown = rowIdx == 1 && colIdx == 2,
                            onClick = {},
                            modifier = Modifier
                                .width(106.dp)
                                .height(122.dp),
                        )
                    }
                }
            }
        }
    }
}
