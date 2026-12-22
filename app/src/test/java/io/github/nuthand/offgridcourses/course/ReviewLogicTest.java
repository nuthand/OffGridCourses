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

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import io.github.nuthand.offgridcourses.gpx.GpxFile;

/** The review screen's helpers: route shape, profile, custom pace, breaks and name editing. */
public class ReviewLogicTest {

    @Test
    public void shapeKeepsEndsAndLimitsPoints() throws Exception {
        final GpxFile.Item track = CourseBuilderTest.load("laliderertal.gpx").items.get(0);
        final RouteShape shape = RouteShape.of(track.points, 100, 50);
        assertEquals(100, shape.xs.length);
        assertEquals(50, shape.profileDistM.length);
        final GpxFile.Point first = track.points.get(0);
        final GpxFile.Point last = track.points.get(track.points.size() - 1);
        assertEquals(shape.x(first.latitude, first.longitude), shape.xs[0], 0.01f);
        assertEquals(shape.y(last.latitude, last.longitude), shape.ys[99], 0.01f);
        // Centred on the whole track: with every point kept, the extremes are equally far either side.
        final RouteShape full = RouteShape.of(track.points, 10_000, 50);
        assertEquals(0, full.minX + full.maxX, 0.5f);
        assertEquals(0, full.minY + full.maxY, 0.5f);
        // The profile runs from 0 to the full length, close to the course distance (8975 m).
        assertEquals(0f, shape.profileDistM[0], 0f);
        assertEquals(8975, shape.profileDistM[49], 15);
        assertTrue(shape.maxElevM > shape.minElevM + 800);
    }

    @Test
    public void profileShowsTheRealHighestAndLowestPoint() throws Exception {
        final GpxFile.Item track = CourseBuilderTest.load("laliderertal.gpx").items.get(0);
        float top = -Float.MAX_VALUE;
        float low = Float.MAX_VALUE;
        for (final GpxFile.Point p : track.points) {
            top = Math.max(top, (float) p.elevation);
            low = Math.min(low, (float) p.elevation);
        }
        for (final int max : new int[]{4, 5, 20, 50, 300}) {
            final RouteShape shape = RouteShape.of(track.points, 600, max);
            assertEquals(max, shape.profileDistM.length);
            assertEquals(top, shape.maxElevM, 0f);
            assertEquals(low, shape.minElevM, 0f);
            for (int i = 1; i < shape.profileDistM.length; i++) {
                assertTrue(shape.profileDistM[i] >= shape.profileDistM[i - 1]);
            }
        }
    }

    @Test
    public void shapeWithoutElevationHasNoProfile() throws Exception {
        final GpxFile.Item route = CourseBuilderTest.load("lakeside-route.gpx").items.get(0);
        final RouteShape shape = RouteShape.of(route.points, 600, 300);
        assertEquals(route.points.size(), shape.xs.length);
        assertTrue(!shape.hasProfile());
    }

    @Test
    public void shapeOfOnePoint() {
        final List<GpxFile.Point> one = new ArrayList<>();
        one.add(new GpxFile.Point(47.4, 11.5, 1000));
        final RouteShape shape = RouteShape.of(one, 600, 300);
        assertEquals(1, shape.xs.length);
        assertTrue(!shape.hasProfile());
    }

    @Test
    public void customPaceAndBreaks() throws Exception {
        final GpxFile.Item track = CourseBuilderTest.load("laliderertal.gpx").items.get(0);
        final Pace custom = new Pace("CUSTOM", 350, 600, 4.5);
        final CourseBuilder.Course plain = CourseBuilder.build(track, "x", custom, 0, 1796900000000L);
        // 8975 m, 850 m up, 36 m down: 1.994 h across, 2.489 h vertical, 2.489 + 1.994 / 2 = 3.486 h.
        assertEquals(12549, plain.seconds, 6);
        final CourseBuilder.Course breaks = CourseBuilder.build(track, "x", custom, 10, 1796900000000L);
        assertEquals(plain.seconds * 7.0 / 6.0, breaks.seconds, 2);
    }

    @Test
    public void typedNamesAreCutAtWholeCharacters() {
        final String typed = "Über die Höfats und zurück zum Gästehaus";
        final String cut = CourseBuilder.shorten(typed, CourseBuilder.MAX_NAME_BYTES);
        assertTrue(cut.getBytes(StandardCharsets.UTF_8).length <= 32);
        assertTrue(typed.startsWith(cut));
        assertEquals("Über die Höfats und zurück zu", cut);
        // A short name is left alone, spaces included, so typing a space is possible.
        assertEquals("Rundweg ", CourseBuilder.shorten("Rundweg ", 32));
    }

    @Test
    public void evenPickIncludesEnds() {
        final int[] p = RouteShape.pick(1000, 7);
        assertEquals(0, p[0]);
        assertEquals(999, p[6]);
        for (int i = 1; i < p.length; i++) {
            assertTrue(p[i] > p[i - 1]);
        }
    }
}
