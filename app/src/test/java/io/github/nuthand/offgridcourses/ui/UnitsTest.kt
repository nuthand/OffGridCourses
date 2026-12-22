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

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** Metric and imperial figures, the scale bar and what the first start chooses. */
class UnitsTest {
    private val metric = Units(false)
    private val imperial = Units(true)
    private val before = Locale.getDefault()

    @Before
    fun english() = Locale.setDefault(Locale.US)

    @After
    fun restore() = Locale.setDefault(before)

    @Test
    fun distancesAndHeights() {
        assertEquals("7.34\u00A0km", metric.distance(7340.0))
        assertEquals("4.56\u00A0mi", imperial.distance(7340.0))
        assertEquals("850\u00A0m", metric.height(850.0))
        assertEquals("2,789\u00A0ft", imperial.height(850.0))
        assertEquals("-164\u00A0ft", imperial.height(-50.0))
    }

    @Test
    fun heightsTypedInFeetDoNotDrift() {
        for (feet in -1600..29500) {
            val metres = imperial.heightToMetres(feet.toDouble())
            assertEquals(feet.toString(), imperial.heightInput(metres))
        }
    }

    /** Swedish writes a minus sign that is not the one on the keyboard; the box needs the plain one. */
    @Test
    fun heightInputKeepsItsSignInEveryLanguage() {
        for (tag in listOf("en-US", "sv-SE", "nb-NO", "nl-NL", "de-CH", "ar-EG")) {
            Locale.setDefault(Locale.forLanguageTag(tag))
            assertEquals(tag, "-1164", imperial.heightInput(-1164 * Units.M_PER_FT))
            assertEquals(tag, "-12", metric.heightInput(-12.0))
        }
    }

    @Test
    fun scaleBarIsRoundAndFits() {
        for (units in listOf(metric, imperial)) {
            var metres = 12f
            while (metres < 200_000f) {
                val bar = units.scaleLength(metres)
                assertTrue("$bar in $metres", bar <= metres * 1.0001 && bar >= metres / 2.6)
                metres *= 1.07f
            }
        }
        assertEquals("500\u00A0m", metric.scaleLabel(metric.scaleLength(700f)))
        assertEquals("2\u00A0km", metric.scaleLabel(metric.scaleLength(3000f)))
        assertEquals("200\u00A0ft", imperial.scaleLabel(imperial.scaleLength(100f)))
        assertEquals("0.5\u00A0mi", imperial.scaleLabel(imperial.scaleLength(1000f)))
    }

    @Test
    fun regionsWithMilesAndFeet() {
        fun imperialFor(tag: String) = Units.regionIsImperial(Locale.forLanguageTag(tag))
        assertTrue(imperialFor("en-US"))
        assertTrue(imperialFor("es-US"))
        for (tag in listOf("nl-NL", "en-NL", "en-GB", "de-DE", "fr-CA", "en", "nl")) assertFalse(tag, imperialFor(tag))
        // A region or measurement system set apart from the language.
        assertFalse(imperialFor("en-US-u-ms-metric"))
        assertTrue(imperialFor("nl-NL-u-ms-ussystem"))
        assertFalse(imperialFor("en-US-u-rg-nlzzzz"))
    }

    @Test
    fun theFirstStartFollowsTheRegionAndAfterThatOnlyTheUser() {
        val us = Locale.US
        val nl = Locale.forLanguageTag("nl-NL")
        // New user.
        assertEquals(UnitChoice.IMPERIAL, UnitChoice.atStart(null, false, us))
        assertEquals(UnitChoice.METRIC, UnitChoice.atStart(null, false, nl))
        // Used the app before it had units: metric, whatever the region.
        assertEquals(UnitChoice.METRIC, UnitChoice.atStart(null, true, us))
        // Chosen: stays, also in another region.
        assertEquals(UnitChoice.METRIC, UnitChoice.atStart("METRIC", true, us))
        assertEquals(UnitChoice.IMPERIAL, UnitChoice.atStart("IMPERIAL", true, nl))
        // Automatic in a test build: what it showed.
        assertEquals(UnitChoice.IMPERIAL, UnitChoice.atStart("AUTO", true, us))
        assertEquals(UnitChoice.METRIC, UnitChoice.atStart("AUTO", true, nl))
    }
}
