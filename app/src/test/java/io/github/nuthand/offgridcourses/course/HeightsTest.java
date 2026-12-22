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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.nuthand.offgridcourses.fit.CourseFile;
import io.github.nuthand.offgridcourses.gpx.GpxFile;
import io.github.nuthand.offgridcourses.gpx.GpxParser;

/** Tracks with missing heights, and recordings with very many points. */
public class HeightsTest {
    private static final long START = 1796900000000L;

    /** A straight line north, climbing 100 m per km, without heights from one point up to another. */
    private static GpxFile.Item track(final double stepM, final int n, final int missingFrom, final int missingTo) throws Exception {
        final StringBuilder b = new StringBuilder("<gpx><trk><trkseg>");
        for (int i = 0; i < n; i++) {
            b.append(String.format(Locale.ROOT, "<trkpt lat=\"%.9f\" lon=\"8\">", 47 + i * stepM / 111_195));
            if (i < missingFrom || i >= missingTo) {
                b.append(String.format(Locale.ROOT, "<ele>%.3f</ele>", 1000 + i * stepM / 10));
            }
            b.append("</trkpt>");
        }
        b.append("</trkseg></trk></gpx>");
        return GpxParser.parse(new ByteArrayInputStream(b.toString().getBytes(StandardCharsets.UTF_8))).items.get(0);
    }

    private static CourseBuilder.Course dav(final GpxFile.Item item) {
        return CourseBuilder.build(item, "x", Pace.DAV, 0, START);
    }

    @Test
    public void aShortGapIsFilled() throws Exception {
        final CourseBuilder.Course whole = dav(track(10, 1001, 0, 0));
        for (final int[] gap : new int[][]{{500, 501}, {500, 545}, {0, 5}, {996, 1001}}) {
            final CourseBuilder.Course c = dav(track(10, 1001, gap[0], gap[1]));
            assertTrue(c.hasElevation);
            assertFalse(c.heightsIncomplete);
            assertEquals(whole.ascentM, c.ascentM, 6);
            assertEquals(whole.seconds, c.seconds, 60);
        }
        final List<GpxFile.Point> filled = Heights.fill(track(10, 1001, 500, 501).points);
        assertEquals(1500, filled.get(500).elevation, 0.05);
        assertTrue(RouteShape.of(track(10, 1001, 500, 501).points, 600, 300).hasProfile());
    }

    @Test
    public void aLongGapIsReportedNotGuessed() throws Exception {
        for (final int[] gap : new int[][]{{400, 500}, {0, 20}, {980, 1001}}) {
            final CourseBuilder.Course c = dav(track(10, 1001, gap[0], gap[1]));
            assertFalse(c.hasElevation);
            assertTrue(c.heightsIncomplete);
            assertEquals(0, c.ascentM, 0);
        }
    }

    @Test
    public void noHeightsAtAllIsNotAProblem() throws Exception {
        final GpxFile.Item none = track(10, 101, 0, 101);
        assertSame(none.points, Heights.fill(none.points));
        assertFalse(dav(none).hasElevation);
        assertFalse(dav(none).heightsIncomplete);
    }

    @Test
    public void denseRecordingsKeepTheRightTime() throws Exception {
        for (final double step : new double[]{0.3, 0.5, 1, 1.3, 2, 5}) {
            final int n = (int) Math.round(5000 / step) + 1;
            final CourseBuilder.Course c = CourseBuilder.build(track(step, n, 0, n), "x", Pace.level("F", 5), 0, START);
            assertEquals("a point every " + step + " m", 3600, c.seconds, 8);
            assertEquals(5000, c.distanceM, 10);
            final List<CourseFile.Point> p = c.points;
            assertEquals(Math.round(c.distanceM * 100), p.get(p.size() - 1).distanceCm);
            for (int i = 1; i < p.size(); i++) {
                assertTrue(p.get(i).time > p.get(i - 1).time);
                assertTrue(p.get(i).distanceCm > p.get(i - 1).distanceCm);
            }
        }
    }

    @Test
    public void namedPointsAndTurnsStayInPlaceOnADenseRecording() {
        // 1 km north, then 1 km east, with a point every half metre.
        final StringBuilder b = new StringBuilder("<gpx><trk><trkseg>");
        final double lon = 111_195 * Math.cos(Math.toRadians(47));
        for (int i = 0; i <= 4000; i++) {
            b.append(String.format(Locale.ROOT, "<trkpt lat=\"%.9f\" lon=\"%.9f\"/>",
                    47 + Math.min(i, 2000) * 0.5 / 111_195, 8 + Math.max(0, i - 2000) * 0.5 / lon));
        }
        b.append("</trkseg></trk></gpx>");
        final GpxFile.Item item;
        try {
            item = GpxParser.parse(new ByteArrayInputStream(b.toString().getBytes(StandardCharsets.UTF_8))).items.get(0);
        } catch (final Exception e) {
            throw new AssertionError(e);
        }
        final List<CoursePoints.Named> named = new ArrayList<>();
        named.add(new CoursePoints.Named("Hut", 47 + 500.0 / 111_195, 8));
        final CourseBuilder.Course c = CourseBuilder.build(item, "x", Pace.level("F", 5), 0, START, false, true, named);
        assertEquals(1, c.onRoute.size());
        assertEquals(500, c.onRouteAlongM.get(0), 2);
        final long start = c.points.get(0).time;
        for (final CourseFile.CoursePoint p : c.coursePoints) {
            // At 5 km/h, time and distance go together all along the course.
            assertEquals(p.distanceCm / 100.0 / 5000 * 3600, p.time - start, 8);
        }
    }
}
