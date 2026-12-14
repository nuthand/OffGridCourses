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
package io.github.nuthand.offgridcourses.fit;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.List;

/**
 * A fixed course for the tests: a made-up 590 m walk along the lakeside promenade in Lucerne,
 * the points of lakeside-route.gpx as the app converts them, at 1.4 m/s.
 */
public final class TestCourse {
    public static final String NAME = "OffGrid test course";
    public static final String PRODUCT_NAME = "OffGrid Courses";

    /** Semicircles, seconds from the start, and distances (cm). */
    private static final long[][] POINTS = {
            {561358561, 99127153, 0, 0},
            {561359527, 99132796, 26, 3705},
            {561361150, 99138976, 57, 7921},
            {561362903, 99144798, 86, 11973},
            {561364204, 99151658, 118, 16507},
            {561366208, 99157480, 148, 20659},
            {561368511, 99162754, 176, 24644},
            {561370372, 99169518, 209, 29288},
            {561371768, 99176056, 240, 33650},
            {561374082, 99181711, 270, 37848},
            {561376647, 99186328, 297, 41637},
            {561378759, 99192699, 330, 46147},
            {561380393, 99199321, 362, 50630},
            {561383161, 99204236, 391, 54686},
            {561385810, 99209736, 421, 58971},
    };

    private TestCourse() {
    }

    @NonNull
    public static List<CourseFile.Point> points(final long startFitTime) {
        final List<CourseFile.Point> points = new ArrayList<>(POINTS.length);
        for (final long[] p : POINTS) {
            points.add(new CourseFile.Point((int) p[0], (int) p[1], startFitTime + p[2], p[3]));
        }
        return points;
    }

    @NonNull
    public static byte[] build(final long unixMillis) {
        return CourseFile.build(NAME, PRODUCT_NAME, points(FitWriter.fitTime(unixMillis)));
    }
}
