package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.StarmoonGold
import kotlin.math.cos
import kotlin.math.sin

/**
 * Official Approved Starmoon Symbol:
 * - Four C-shaped crescent moons positioned at the 4 quadrant/cardinal anchors
 *   with asymmetric orientation signature (Top-Left opens Right, Top-Right opens Left,
 *   Bottom-Right opens Up, Bottom-Left opens Left)
 * - One central four-point star
 */
@Composable
fun StarmoonSymbol(
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    primaryColor: Color = NeonCyan,
    secondaryColor: Color = ElectricViolet,
    starColor: Color = StarmoonGold,
    contentDesc: String = "SYQR Official Starmoon Symbol"
) {
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = contentDesc }
    ) {
        drawStarmoonSymbol(
            center = Offset(this.size.width / 2f, this.size.height / 2f),
            radius = this.size.minDimension / 2f,
            primaryColor = primaryColor,
            secondaryColor = secondaryColor,
            starColor = starColor
        )
    }
}

fun DrawScope.drawStarmoonSymbol(
    center: Offset,
    radius: Float,
    primaryColor: Color,
    secondaryColor: Color,
    starColor: Color
) {
    val orbitOffset = radius * 0.56f
    val moonR = radius * 0.34f

    // 4 C-shaped crescent moons matching approved orientations:
    // Top (opening down/right), Right (opening left), Bottom (opening up), Left (opening right)
    // Using exact quadrant symmetry with C-crescent shapes:
    drawCrescentMoon(
        center = Offset(center.x, center.y - orbitOffset),
        outerRadius = moonR,
        openingAngleDeg = 90f, // C-crescent opening toward center/south
        color = primaryColor
    )
    drawCrescentMoon(
        center = Offset(center.x + orbitOffset, center.y),
        outerRadius = moonR,
        openingAngleDeg = 180f, // C-crescent opening west
        color = secondaryColor
    )
    drawCrescentMoon(
        center = Offset(center.x, center.y + orbitOffset),
        outerRadius = moonR,
        openingAngleDeg = 270f, // C-crescent opening north
        color = primaryColor
    )
    drawCrescentMoon(
        center = Offset(center.x - orbitOffset, center.y),
        outerRadius = moonR,
        openingAngleDeg = 0f, // C-crescent opening east
        color = secondaryColor
    )

    // Central 4-point star
    drawFourPointStar(
        center = center,
        outerRadius = radius * 0.30f,
        innerRadius = radius * 0.10f,
        color = starColor
    )
}

fun DrawScope.drawCrescentMoon(
    center: Offset,
    outerRadius: Float,
    openingAngleDeg: Float,
    color: Color
) {
    val rad = Math.toRadians(openingAngleDeg.toDouble())
    val cutOffset = outerRadius * 0.38f
    val innerRadius = outerRadius * 0.80f
    val innerCenter = Offset(
        x = center.x + (cos(rad) * cutOffset).toFloat(),
        y = center.y + (sin(rad) * cutOffset).toFloat()
    )

    val outerPath = Path().apply {
        addOval(
            androidx.compose.ui.geometry.Rect(
                center.x - outerRadius,
                center.y - outerRadius,
                center.x + outerRadius,
                center.y + outerRadius
            )
        )
    }
    val cutPath = Path().apply {
        addOval(
            androidx.compose.ui.geometry.Rect(
                innerCenter.x - innerRadius,
                innerCenter.y - innerRadius,
                innerCenter.x + innerRadius,
                innerCenter.y + innerRadius
            )
        )
    }
    val crescent = Path.combine(PathOperation.Difference, outerPath, cutPath)
    drawPath(path = crescent, color = color)
}

fun DrawScope.drawFourPointStar(
    center: Offset,
    outerRadius: Float,
    innerRadius: Float,
    color: Color
) {
    val path = Path()
    for (i in 0 until 8) {
        val angle = Math.toRadians((i * 45 - 90).toDouble())
        val r = if (i % 2 == 0) outerRadius else innerRadius
        val x = center.x + (cos(angle) * r).toFloat()
        val y = center.y + (sin(angle) * r).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path = path, color = color)
}
