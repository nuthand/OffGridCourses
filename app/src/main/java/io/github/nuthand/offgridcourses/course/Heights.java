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

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.List;

import io.github.nuthand.offgridcourses.gpx.GpxFile;

/**
 * Fills short gaps in a track's heights from the points around them, so that one point without a
 * height does not cost the whole course its climb and profile. Longer gaps are left alone: guessing
 * there could hide a hill.
 */
public final class Heights {
    /** The longest stretch between two known heights that is filled in. */
    public static final double MAX_GAP_M = 500;
    /** How far a start or end without heights may be from the nearest known one. */
    public static final double MAX_END_GAP_M = 100;

    private Heights() {
    }

    /** Some points have a height and some do not. */
    public static boolean incomplete(@NonNull final List<GpxFile.Point> points) {
        boolean some = false;
        boolean missing = false;
        for (final GpxFile.Point p : points) {
            some |= p.hasElevation();
            missing |= !p.hasElevation();
        }
        return some && missing;
    }

    /** The points with short gaps filled; the same list when there is nothing to fill. */
    @NonNull
    public static List<GpxFile.Point> fill(@NonNull final List<GpxFile.Point> points) {
        if (!incomplete(points)) {
            return points;
        }
        final int n = points.size();
        final double[] along = new double[n];
        for (int i = 1; i < n; i++) {
            final GpxFile.Point a = points.get(i - 1);
            final GpxFile.Point b = points.get(i);
            along[i] = along[i - 1] + Geo.distance(a.latitude, a.longitude, b.latitude, b.longitude);
        }
        final List<GpxFile.Point> out = new ArrayList<>(points);
        int before = -1; // the last point with a height
        for (int i = 0; i <= n; i++) {
            if (i < n && !points.get(i).hasElevation()) {
                continue;
            }
            if (i - before > 1) {
                fillGap(points, along, out, before, i);
            }
            before = i;
        }
        return out;
    }

    /** Fills the points between two known heights; before is -1 at the start, after n at the end. */
    private static void fillGap(final List<GpxFile.Point> points, final double[] along, final List<GpxFile.Point> out,
                                final int before, final int after) {
        final int n = points.size();
        final boolean open = before < 0 || after >= n;
        final double from = along[Math.max(0, before)];
        final double length = along[Math.min(n - 1, after)] - from;
        if (length > (open ? MAX_END_GAP_M : MAX_GAP_M)) {
            return;
        }
        final double first = points.get(before < 0 ? after : before).elevation;
        final double last = points.get(after >= n ? before : after).elevation;
        for (int i = before + 1; i < after; i++) {
            final double t = length > 0 ? (along[i] - from) / length : 0;
            final GpxFile.Point p = points.get(i);
            out.set(i, new GpxFile.Point(p.latitude, p.longitude, first + (last - first) * t));
        }
    }
}
