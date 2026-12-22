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

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/** What the screens show. The first start picks it by the phone's region; after that, only the user. */
enum class UnitChoice(val units: Units) {
    METRIC(Units(false)),
    IMPERIAL(Units(true));

    companion object {
        /**
         * The choice at the start of the app.
         *
         * @param stored     the saved choice, or null; "AUTO" comes from test builds of 1.1
         * @param usedBefore the app was used before it had units: it showed metric, and keeps it
         */
        fun atStart(stored: String?, usedBefore: Boolean, phone: Locale): UnitChoice =
            values().firstOrNull { it.name == stored }
                ?: if ((stored == null && usedBefore) || !Units.regionIsImperial(phone)) METRIC else IMPERIAL
    }
}

/**
 * Metric or imperial, for what the screens show. Everything inside the app (pacing, courses, the
 * files for the watch) stays metric: only the figures on screen are converted.
 */
data class Units(val imperial: Boolean) {
    /** "7.34 km" or "4.56 mi". */
    fun distance(metres: Double): String =
        String.format(Locale.getDefault(), "%.2f", if (imperial) metres / M_PER_MI else metres / 1000.0) +
            if (imperial) "\u00A0mi" else "\u00A0km"

    /** "850 m" or "2,789 ft": whole metres, or whole feet as US maps write them. */
    fun height(metres: Double): String = heightNumber(metres) + "\u00A0" + heightUnit

    /** The figure of [height] without its unit. */
    fun heightNumber(metres: Double): String =
        if (imperial) NumberFormat.getIntegerInstance().format((metres / M_PER_FT).roundToInt()) else "${metres.roundToInt()}"

    /** The figure for a box to type in: plain digits, with a minus sign below sea level. */
    fun heightInput(metres: Double): String = (if (imperial) metres / M_PER_FT else metres).roundToInt().toString()

    val heightUnit: String get() = if (imperial) "ft" else "m"

    /** A height typed in [heightUnit], in metres. */
    fun heightToMetres(value: Double): Double = if (imperial) value * M_PER_FT else value

    /** A round length for the map's scale bar, in metres, no longer than [metres]. */
    fun scaleLength(metres: Float): Double {
        if (!imperial) return nice(metres.toDouble())
        // Feet up to about a tenth of a mile, then miles.
        return if (metres < M_PER_MI / 10) nice(metres / M_PER_FT) * M_PER_FT else nice(metres / M_PER_MI) * M_PER_MI
    }

    /** The scale bar's label for a length from [scaleLength]. */
    fun scaleLabel(metres: Double): String {
        if (imperial) {
            return if (metres < M_PER_MI / 10 - 0.01) "${(metres / M_PER_FT).roundToInt()}\u00A0ft" else "${short(metres / M_PER_MI)}\u00A0mi"
        }
        return if (metres >= 1000) "${short(metres / 1000)}\u00A0km" else "${metres.roundToInt()}\u00A0m"
    }

    companion object {
        const val M_PER_MI = 1609.344
        const val M_PER_FT = 0.3048

        /** 1, 2 or 5 times a power of ten, not longer than [value]. */
        private fun nice(value: Double): Double {
            if (value <= 0 || value.isNaN() || value.isInfinite()) return 1.0
            val power = 10.0.pow(floor(log10(value)))
            val f = value / power
            return power * when {
                f >= 5 -> 5.0
                f >= 2 -> 2.0
                else -> 1.0
            }
        }

        /** "2" or "0.5": a decimal only when there is one. */
        private fun short(v: Double): String {
            val r = (v * 10).roundToInt() / 10.0
            return if (r == floor(r)) r.toInt().toString() else String.format(Locale.getDefault(), "%.1f", r)
        }

        /** Whether a phone set to this locale measures in miles and feet (the US, Liberia, Myanmar). */
        fun regionIsImperial(locale: Locale): Boolean {
            // Newer Android versions have a setting for the measurement system itself.
            when (locale.getUnicodeLocaleType("ms")) {
                "metric" -> return false
                "ussystem", "uksystem" -> return true
            }
            // A region set apart from the language, for example English with the Netherlands.
            val region = locale.getUnicodeLocaleType("rg")?.takeIf { it.length >= 2 }?.take(2)?.uppercase(Locale.ROOT)
            return (region ?: locale.country) in IMPERIAL_REGIONS
        }

        private val IMPERIAL_REGIONS = setOf("US", "LR", "MM")
    }
}
