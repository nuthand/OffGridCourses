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
package io.github.nuthand.offgridcourses.course;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import io.github.nuthand.offgridcourses.course.Coordinates.Format;
import io.github.nuthand.offgridcourses.course.Coordinates.Parts;

/** The Add waypoint boxes: formats, paste detection and switching between formats. */
public class CoordinateBoxesTest {

    private static Parts parts(final String latHemi, final String lonHemi, final String[] a, final String[] b) {
        return new Parts(latHemi, lonHemi, a, b);
    }

    @Test
    public void boxesGiveThePosition() {
        Coordinates.LatLon p = Coordinates.fromParts(Format.DEG_MIN_SEC,
                parts("N", "E", new String[]{"47", "43", "04"}, new String[]{"12", "02", "08"}));
        assertEquals(47.717778, p.latitude, 1e-6);
        assertEquals(12.035556, p.longitude, 1e-6);

        p = Coordinates.fromParts(Format.DEG_MIN, parts("S", "W", new String[]{"33", "54,5"}, new String[]{"70", "30"}));
        assertEquals(-33.908333, p.latitude, 1e-6);
        assertEquals(-70.5, p.longitude, 1e-9);

        p = Coordinates.fromParts(Format.DECIMAL, parts("N", "E", new String[]{"47.71778"}, new String[]{"12.03556"}));
        assertEquals(47.71778, p.latitude, 1e-9);

        p = Coordinates.fromParts(Format.SWISS, parts("N", "E", new String[]{"2 600 000"}, new String[]{"1'200'000"}));
        assertEquals(46.951081, p.latitude, 1e-6);

        // Not (yet) a position.
        assertEquals(null, Coordinates.fromParts(Format.DEG_MIN_SEC, parts("N", "E", new String[]{"47", "60", "0"}, new String[]{"12", "2", "8"})));
        assertEquals(null, Coordinates.fromParts(Format.DEG_MIN, parts("N", "E", new String[]{"47.5", "3"}, new String[]{"12", "2"})));
        assertEquals(null, Coordinates.fromParts(Format.DECIMAL, parts("N", "E", new String[]{"91"}, new String[]{"12"})));
        assertEquals(null, Coordinates.fromParts(Format.DECIMAL, parts("N", "E", new String[]{""}, new String[]{"12"})));
        assertEquals(null, Coordinates.fromParts(Format.SWISS, parts("N", "E", new String[]{"47.7"}, new String[]{"12.0"})));
    }

    @Test
    public void pasteIsRecognised() {
        Coordinates.Detected d = Coordinates.detect("47°43'04.00\" N 12°02'08.00\" E");
        assertEquals(Format.DEG_MIN_SEC, d.format);
        assertEquals("47", d.parts.a[0]);
        assertEquals("43", d.parts.a[1]);
        assertEquals("4", d.parts.a[2]);
        assertEquals("2", d.parts.b[1]);

        d = Coordinates.detect("N 47° 43.067' E 12° 2.133'");
        assertEquals(Format.DEG_MIN, d.format);
        assertEquals("43.067", d.parts.a[1]);
        assertEquals("2.133", d.parts.b[1]);

        d = Coordinates.detect("-33.9, 18.4");
        assertEquals(Format.DECIMAL, d.format);
        assertEquals("S", d.parts.latHemi);
        assertEquals("33.9", d.parts.a[0]);

        d = Coordinates.detect("Y = 944753  X = 295346");
        assertEquals(Format.SWISS, d.format);
        assertEquals("944753", d.parts.a[0]);
        assertEquals("295346", d.parts.b[0]);

        d = Coordinates.detect("2 600 000 / 1 200 000");
        assertEquals(Format.SWISS, d.format);
        assertEquals("2600000", d.parts.a[0]);

        assertEquals(null, Coordinates.detect("Just a note"));
        assertEquals(null, Coordinates.detect("12345 678"));
    }

    @Test
    public void switchingFormatKeepsThePosition() {
        // In the Bernese Oberland: the Swiss formulas are meant for Switzerland.
        final double lat = 46.625209;
        final double lon = 8.044639;
        for (final Format f : Format.values()) {
            final Coordinates.LatLon back = Coordinates.fromParts(f, Coordinates.toParts(f, lat, lon));
            assertTrue(f + " lost the position", back != null);
            // Within about a metre; the Swiss formulas are approximate, more so outside Switzerland.
            // Minutes with 3 decimals, as Garmin shows them, are good to about 2 m.
            final double tol = f == Format.SWISS ? 1e-5 : f == Format.DEG_MIN ? 1e-5 : 2e-6;
            assertEquals(lat, back.latitude, tol);
            assertEquals(lon, back.longitude, tol);
        }
        final Parts dms = Coordinates.toParts(Format.DEG_MIN_SEC, -33.9999999, -70.5);
        assertEquals("S", dms.latHemi);
        assertEquals("34", dms.a[0]); // 33°59'59.9996" rounds up to 34°0'0"
        assertEquals("0", dms.a[1]);
        assertEquals("W", dms.lonHemi);
        assertEquals("30", dms.b[1]);
    }

    @Test
    public void swissBothWays() {
        // swisstopo's reference: Bern, old observatory.
        final double[] en = Coordinates.wgs84ToSwiss(46.951081, 7.438637);
        assertEquals(2600000, en[0], 1.5);
        assertEquals(1200000, en[1], 1.5);
        final Parts p = Coordinates.toParts(Format.SWISS, 46.044127, 8.730499);
        assertEquals("2700000", p.a[0]);
        assertEquals("1100000", p.b[0]);
    }
}
