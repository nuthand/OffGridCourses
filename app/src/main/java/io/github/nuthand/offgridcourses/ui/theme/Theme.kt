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
package io.github.nuthand.offgridcourses.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Colours from the approved mockups: forest green on a light ground, orange for routes.
val Forest = Color(0xFF1E5A47)
val ForestLight = Color(0xFFDCEBE3)
val Ground = Color(0xFFF6F7F4)
val Route = Color(0xFFC25B17)
val Ink = Color(0xFF1B1F1D)
val InkMuted = Color(0xFF4E5652)
val Line = Color(0xFFE1E5E1)
val Ok = Color(0xFF2E7D4F)
val Warn = Color(0xFF8F3A0C)

private val LightColors = lightColorScheme(
    primary = Forest,
    onPrimary = Color.White,
    primaryContainer = ForestLight,
    onPrimaryContainer = Color(0xFF164536),
    secondary = Route,
    // Tonal buttons and selected segments: light green, not Material's default lilac.
    secondaryContainer = ForestLight,
    onSecondaryContainer = Color(0xFF164536),
    // Labels about the route ("on the route"): light orange, like the route on the map.
    tertiary = Route,
    tertiaryContainer = Color(0xFFFBE3D2),
    onTertiaryContainer = Color(0xFF6B2E08),
    background = Ground,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = Color(0xFFEEF2EF),
    // The track of a switch that is off: grey-green, not Material's default lilac.
    surfaceContainerHighest = Color(0xFFE3E8E4),
    onSurfaceVariant = InkMuted,
    outline = Color(0xFF8A938E),
    outlineVariant = Line,
    error = Warn,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8FD1B4),
    onPrimary = Color(0xFF00382A),
    primaryContainer = Color(0xFF0F4A39),
    onPrimaryContainer = ForestLight,
    secondary = Color(0xFFFFB68C),
    secondaryContainer = Color(0xFF244A3D),
    onSecondaryContainer = ForestLight,
    tertiary = Color(0xFFFFB68C),
    tertiaryContainer = Color(0xFF5C2A0A),
    onTertiaryContainer = Color(0xFFFFDBC8),
    background = Color(0xFF121614),
    surface = Color(0xFF1A1F1C),
    surfaceVariant = Color(0xFF232A26),
    surfaceContainerHighest = Color(0xFF2E3531),
    outlineVariant = Color(0xFF39413D),
)

@Composable
fun OffGridTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}
