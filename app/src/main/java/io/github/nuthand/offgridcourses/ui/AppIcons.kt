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

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * The few icons the app needs beyond Material's core set, drawn as 24 dp outline icons in the
 * same style. Tinted like any other icon.
 */
internal object AppIcons {
    private fun outline(name: String, vararg paths: String): ImageVector {
        val b = ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        )
        for (d in paths) {
            b.addPath(
                pathData = addPathNodes(d),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return b.build()
    }

    /** A broken chain link: disconnect. */
    val LinkOff: ImageVector by lazy {
        outline("LinkOff", "M9 17H7a5 5 0 0 1 0-10h2", "M15 7h2a5 5 0 0 1 2.9 9.07", "M8 12h2", "M3 3l18 18")
    }

    /** A winding line: a track or route. */
    val Route: ImageVector by lazy {
        outline("Route", "M4 18c3 0 3-5 6-5s3 4 6 4 2-9 4-11", "M4 16.5a1.5 1.5 0 1 0 0 3a1.5 1.5 0 1 0 0-3z")
    }

    /** A watch: round face and strap. */
    val Watch: ImageVector by lazy {
        outline("Watch", "M12 6a6 6 0 1 0 0 12a6 6 0 1 0 0-12z", "M9 6l1-4h4l1 4", "M9 18l1 4h4l1-4")
    }

    /** A folder with a route in it: open a file. */
    val OpenFile: ImageVector by lazy {
        outline("OpenFile", "M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z", "M8 15l3-3 2 2 3-3")
    }

    /** A map pin with a plus: add a waypoint. */
    val AddPin: ImageVector by lazy {
        outline("AddPin", "M12 21s-7-6.2-7-11.5A7 7 0 0 1 19 9.5c0 5.3-7 11.5-7 11.5z", "M12 6.5v6", "M9 9.5h6")
    }

    /** A map pin: a waypoint. */
    val Pin: ImageVector by lazy {
        outline("Pin", "M12 21s-7-6.2-7-11.5A7 7 0 0 1 19 9.5c0 5.3-7 11.5-7 11.5z", "M12 7a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0-5z")
    }

    /** A turn arrow: turn instructions. */
    val Turn: ImageVector by lazy {
        outline("Turn", "M7 20V10a3 3 0 0 1 3-3h9", "M15 3l4 4-4 4")
    }

    /** A ruler: units. */
    val Ruler: ImageVector by lazy {
        outline(
            "Ruler",
            "M3 15.5L15.5 3 21 8.5 8.5 21z",
            "M7 11.5l2 2", "M10 8.5l2 2", "M13 5.5l2 2",
        )
    }

    /** A clipboard: paste. */
    val Paste: ImageVector by lazy {
        outline("Paste", "M9 3h6v4H9z", "M16 5h2a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2h2")
    }
}
