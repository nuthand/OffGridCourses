/*  Copyright (C) 2026 OffGrid Courses contributors

    This file is part of OffGrid Courses.

    OffGrid Courses is free software: you can redistribute it and/or modify
    it under the terms of the GNU Affero General Public License as published
    by the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    OffGrid Courses is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU Affero General Public License for more details.

    You should have received a copy of the GNU Affero General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>. */
package io.github.nuthand.offgridcourses.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Rings at the spacing of a 10-ring summit, plus two thin ones outside, so the fade ends on thin lines. */
private const val SPACING = 10
private const val RINGS = 12
private const val SCALE = 1.12f
private const val ROTATION = -0.35f
private const val STEPS = 72

/**
 * A decoration for the home screen: the contour lines of a summit in the lower right, as on a
 * topographic map, fading out towards the buttons and the left edge. As on such a map, every
 * fifth line is an index contour, a little stronger, with four thin lines in between.
 * Always the same shape; drawn in the primary colour, so it
 * follows light and dark mode. Left out when the screen is too wide for it (landscape).
 *
 * Sizes are in 1/200 of the screen width, as in the approved sketch.
 */
@Composable
internal fun ContourBackdrop(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    Spacer(
        modifier
            // Its own layer, so the fade only takes away from the lines.
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                val w = size.width
                val h = size.height
                if (w <= 0f || h < w * 1.4f) return@drawWithCache onDrawBehind { }
                val u = w / 200f
                val cx = 160f * u
                val cy = h - 68f * u
                val rings = (1..RINGS).map { k -> ringPath(k, cx, cy, u) }
                val thin = Stroke(width = 1.dp.toPx())
                val index = Stroke(width = 1.75.dp.toPx())
                val fade = Brush.radialGradient(
                    0f to Color.Black,
                    0.35f to Color.Black,
                    1f to Color.Transparent,
                    center = Offset(165f * u, h - 55f * u),
                    radius = 175f * u,
                )
                onDrawBehind {
                    rings.forEachIndexed { i, path ->
                        val isIndex = (i + 1) % 5 == 0
                        drawPath(path, color.copy(alpha = if (isIndex) 0.22f else 0.13f), style = if (isIndex) index else thin)
                    }
                    drawRect(fade, blendMode = BlendMode.DstIn)
                }
            },
    )
}

/** Ring k: an ellipse with a slight wobble, larger and lower for the outer rings. */
private fun ringPath(k: Int, cx: Float, cy: Float, u: Float): Path {
    val f = k / SPACING.toFloat()
    val centreX = cx - 6f * f * SCALE * u
    val centreY = cy + 10f * f * SCALE * u
    val rx = (10f + 110f * f) * SCALE * u
    val ry = (7f + 80f * f) * SCALE * u
    val seed = 1.3f + k * 0.35f
    val c = cos(ROTATION)
    val s = sin(ROTATION)
    return Path().apply {
        for (i in 0..STEPS) {
            val t = i / STEPS.toFloat() * 2f * PI.toFloat()
            val wobble = 1f + 0.09f * sin(3 * t + seed) + 0.06f * sin(5 * t + 2 * seed) + 0.04f * cos(7 * t + 3 * seed)
            val x = cos(t) * rx * wobble
            val y = sin(t) * ry * wobble
            val px = centreX + x * c - y * s
            val py = centreY + x * s + y * c
            if (i == 0) moveTo(px, py) else lineTo(px, py)
        }
        close()
    }
}
