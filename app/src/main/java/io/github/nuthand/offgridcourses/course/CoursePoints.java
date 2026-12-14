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
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

import io.github.nuthand.offgridcourses.gpx.GpxFile;

/**
 * Points along a course that the watch announces while navigating: turns on drawn routes, and
 * named points from waypoints that lie on the route.
 */
public final class CoursePoints {

    /** A track or route counts as drawn when its points are on average further apart than this. */
    public static final double DRAWN_SPACING_M = 40;
    /** A waypoint at most this far from the course becomes a named point on it. */
    public static final double ON_ROUTE_M = 50;
    /**
     * Named points keep at most as much as a course name (32 bytes of UTF-8). Gadgetbridge sets no
     * limit, so the watch decides what it shows; waypoint names, at most 31, fit whole.
     */
    public static final int MAX_POINT_NAME_BYTES = CourseBuilder.MAX_NAME_BYTES;

    // FIT course_point types.
    public static final int TYPE_GENERIC = 0;
    public static final int TYPE_LEFT = 6;
    public static final int TYPE_RIGHT = 7;
    public static final int TYPE_SLIGHT_LEFT = 19;
    public static final int TYPE_SHARP_LEFT = 20;
    public static final int TYPE_SLIGHT_RIGHT = 21;
    public static final int TYPE_SHARP_RIGHT = 22;
    public static final int TYPE_U_TURN = 23;

    // Gadgetbridge's GpxTurnDetector thresholds, in degrees.
    private static final double ANGLE_SLIGHT = 30;
    private static final double ANGLE_REGULAR = 60;
    private static final double ANGLE_SHARP = 120;
    private static final double ANGLE_REVERSE = 150;

    /** A waypoint offered as a named point. */
    public static final class Named {
        @NonNull public final String name;
        public final double latitude;
        public final double longitude;

        public Named(@NonNull final String name, final double latitude, final double longitude) {
            this.name = name;
            this.latitude = latitude;
            this.longitude = longitude;
        }
    }

    /** A turn at a point of the course. */
    static final class Turn {
        final int index;
        final int type;

        Turn(final int index, final int type) {
            this.index = index;
            this.type = type;
        }
    }

    /** Where a waypoint lies along the course. */
    static final class Placed {
        final double distanceM;
        final double offsetM;

        Placed(final double distanceM, final double offsetM) {
            this.distanceM = distanceM;
            this.offsetM = offsetM;
        }
    }

    private CoursePoints() {
    }

    /** Routes are drawn by hand; tracks and lines count as drawn when their points are far apart. */
    public static boolean isDrawn(@NonNull final GpxFile.Kind kind, final double distanceM, final int points) {
        return kind == GpxFile.Kind.ROUTE || (points > 1 && distanceM / (points - 1) > DRAWN_SPACING_M);
    }

    /** A name cut to {@link #MAX_POINT_NAME_BYTES}, without splitting a character. */
    @NonNull
    public static String pointName(@NonNull final String name) {
        return CourseBuilder.shorten(name.trim(), MAX_POINT_NAME_BYTES);
    }

    /**
     * Turns along the points, as Gadgetbridge's GpxTurnDetector finds them: the direction is
     * compared over stretches of more than 5 m, a bend spread over less than 25 m counts as one
     * turn, and bends under 30° are ignored.
     */
    @NonNull
    static List<Turn> turns(@NonNull final List<GpxFile.Point> points, @NonNull final double[] distance) {
        final List<Turn> turns = new ArrayList<>();
        int prevPoint = -1;
        int turnPoint = -1;
        double prevBearing = Double.NaN;
        for (int point = 0; point < points.size(); point++) {
            if (prevPoint >= 0 && distance[point] - distance[prevPoint] > 5) {
                if (turnPoint < 0) {
                    turnPoint = prevPoint;
                }
                final double turnDistance = distance[point] - distance[turnPoint];
                final double bearing = Math.round(bearing(points.get(turnPoint), points.get(point)));
                final double angle = (bearing - prevBearing + 360) % 360;
                final boolean isTurning = angle >= 10 && angle <= 350 && turnDistance < 25;
                if (!isTurning) {
                    final Integer type = turnType(angle);
                    if (type != null) {
                        turns.add(new Turn(turnPoint, type));
                    }
                    prevBearing = bearing;
                    turnPoint = -1;
                }
            }
            prevPoint = point;
        }
        return turns;
    }

    @Nullable
    static Integer turnType(final double angle) {
        if (!(angle >= ANGLE_SLIGHT && angle <= 360 - ANGLE_SLIGHT)) {
            return null; // also NaN, before the first direction is known
        }
        if (angle < ANGLE_REGULAR) return TYPE_SLIGHT_RIGHT;
        if (angle < ANGLE_SHARP) return TYPE_RIGHT;
        if (angle < ANGLE_REVERSE) return TYPE_SHARP_RIGHT;
        if (angle <= 360 - ANGLE_REVERSE) return TYPE_U_TURN;
        if (angle <= 360 - ANGLE_SHARP) return TYPE_SHARP_LEFT;
        if (angle <= 360 - ANGLE_REGULAR) return TYPE_LEFT;
        return TYPE_SLIGHT_LEFT;
    }

    /** Initial bearing from a to b, 0 to 360 degrees, north 0, east 90. */
    static double bearing(final GpxFile.Point a, final GpxFile.Point b) {
        final double lat1 = Math.toRadians(a.latitude);
        final double lat2 = Math.toRadians(b.latitude);
        final double dLon = Math.toRadians(b.longitude - a.longitude);
        final double y = Math.sin(dLon) * Math.cos(lat2);
        final double x = Math.cos(lat1) * Math.sin(lat2) - Math.sin(lat1) * Math.cos(lat2) * Math.cos(dLon);
        return (Math.toDegrees(Math.atan2(y, x)) + 360) % 360;
    }

    /**
     * Where a waypoint lies along the course: the nearest spot on any stretch, if within
     * {@link #ON_ROUTE_M}. Uses a flat projection around the waypoint, fine at these distances.
     */
    @Nullable
    static Placed place(final double lat, final double lon, @NonNull final List<GpxFile.Point> points, @NonNull final double[] distance) {
        final double mPerDegLat = 111_195.0;
        final double mPerDegLon = 111_195.0 * Math.cos(Math.toRadians(lat));
        double best = Double.MAX_VALUE;
        double along = 0;
        for (int i = 0; i + 1 < points.size(); i++) {
            final double ax = (points.get(i).longitude - lon) * mPerDegLon;
            final double ay = (points.get(i).latitude - lat) * mPerDegLat;
            final double bx = (points.get(i + 1).longitude - lon) * mPerDegLon;
            final double by = (points.get(i + 1).latitude - lat) * mPerDegLat;
            final double dx = bx - ax;
            final double dy = by - ay;
            final double len2 = dx * dx + dy * dy;
            final double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, -(ax * dx + ay * dy) / len2));
            final double px = ax + t * dx;
            final double py = ay + t * dy;
            final double d = Math.sqrt(px * px + py * py);
            if (d < best) {
                best = d;
                along = distance[i] + t * (distance[i + 1] - distance[i]);
            }
        }
        return best <= ON_ROUTE_M ? new Placed(along, best) : null;
    }
}
