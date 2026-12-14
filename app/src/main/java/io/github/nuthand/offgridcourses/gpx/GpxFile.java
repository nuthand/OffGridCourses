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
package io.github.nuthand.offgridcourses.gpx;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** What a GPX file holds: tracks, routes and waypoints, in file order. */
public final class GpxFile {

    public static final class Point {
        public final double latitude;
        public final double longitude;
        /** Elevation in metres, or NaN if the point has none. */
        public final double elevation;

        public Point(final double latitude, final double longitude, final double elevation) {
            this.latitude = latitude;
            this.longitude = longitude;
            this.elevation = elevation;
        }

        public boolean hasElevation() {
            return !Double.isNaN(elevation);
        }
    }

    public enum Kind { TRACK, ROUTE }

    /** A track (all its segments joined) or a route. */
    public static final class Item {
        @NonNull public final Kind kind;
        @Nullable public final String name;
        @NonNull public final List<Point> points;
        public final int segments;

        Item(@NonNull final Kind kind, @Nullable final String name, @NonNull final List<Point> points, final int segments) {
            this.kind = kind;
            this.name = name;
            this.points = Collections.unmodifiableList(points);
            this.segments = segments;
        }

        public boolean hasElevation() {
            if (points.isEmpty()) {
                return false;
            }
            for (final Point p : points) {
                if (!p.hasElevation()) {
                    return false;
                }
            }
            return true;
        }
    }

    public static final class Waypoint {
        @Nullable public final String name;
        @NonNull public final Point point;

        Waypoint(@Nullable final String name, @NonNull final Point point) {
            this.name = name;
            this.point = point;
        }
    }

    /** The file's metadata name. Deliberately not used for course names: map apps put the source there. */
    @Nullable public final String metadataName;
    @NonNull public final List<Item> items;
    @NonNull public final List<Waypoint> waypoints;

    GpxFile(@Nullable final String metadataName, @NonNull final List<Item> items, @NonNull final List<Waypoint> waypoints) {
        this.metadataName = metadataName;
        this.items = Collections.unmodifiableList(new ArrayList<>(items));
        this.waypoints = Collections.unmodifiableList(new ArrayList<>(waypoints));
    }
}
