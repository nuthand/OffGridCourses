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
package io.github.nuthand.offgridcourses

/**
 * The waypoints collected by hand or from other apps, as text for the app's settings: they stay
 * until they are sent or removed, also when Android closes the app in the background. One line
 * per waypoint, with tabs between the fields.
 */
internal object WaypointStore {
    fun encode(waypoints: List<WaypointDraft>): String = waypoints.filter { !it.fromFile && it.sent == Sent.NO }.joinToString("\n") { w ->
        listOf(
            w.id, w.latitude, w.longitude, if (w.elevation.isNaN()) "" else w.elevation,
            if (w.checked) 1 else 0, if (w.alsoSaved) 1 else 0, w.name.replace(Regex("[\\t\\r\\n]"), " "),
        ).joinToString("\t")
    }

    /** The waypoints from [encode]; lines that cannot be read are left out. */
    fun decode(text: String?): List<WaypointDraft> = text.orEmpty().split("\n").mapNotNull { line ->
        val f = line.split("\t")
        if (f.size != 7) return@mapNotNull null
        val id = f[0].toLongOrNull() ?: return@mapNotNull null
        val lat = f[1].toDoubleOrNull()?.takeIf { it in -90.0..90.0 } ?: return@mapNotNull null
        val lon = f[2].toDoubleOrNull()?.takeIf { it in -180.0..180.0 } ?: return@mapNotNull null
        val name = f[6].takeIf { it.isNotBlank() } ?: return@mapNotNull null
        WaypointDraft(id, name, lat, lon, f[3].toDoubleOrNull() ?: Double.NaN, f[4] == "1", fromFile = false, alsoSaved = f[5] == "1")
    }.distinctBy { it.id }
}
