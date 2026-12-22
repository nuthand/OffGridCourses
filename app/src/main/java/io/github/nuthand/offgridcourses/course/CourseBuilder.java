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

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import io.github.nuthand.offgridcourses.fit.CourseFile;
import io.github.nuthand.offgridcourses.fit.FitWriter;
import io.github.nuthand.offgridcourses.gpx.GpxFile;

/**
 * Turns one GPX track or route into a FIT course:
 * <ul>
 *     <li>points on the same spot as the previous one are dropped, so time always moves forward;</li>
 *     <li>distances follow the WGS84 ellipsoid, as in Gadgetbridge;</li>
 *     <li>short gaps in the heights are filled from the points around them;</li>
 *     <li>climb and descent count only changes of at least 5 m, so elevation jitter between
 *         points does not add up to metres that are not there;</li>
 *     <li>the total time comes from the chosen pace, and is spread over the points by each
 *         stretch's share of the effort, so the watch expects slower progress on steep parts;</li>
 *     <li>a recording with several points per second of walking is thinned to about one per
 *         second, the shortest step the watch's times can hold.</li>
 * </ul>
 */
public final class CourseBuilder {
    public static final double MIN_STEP_M = 0.1;
    public static final double ELEVATION_THRESHOLD_M = 5.0;
    /** How far the times may run behind before points are left out, in seconds. */
    static final long MAX_LAG_S = 5;
    /**
     * Course names longer than this many UTF-8 bytes are shortened. The Forerunner 945 shows at most
     * 32 characters, which is also the longest name it lets you type on the watch.
     */
    public static final int MAX_NAME_BYTES = 32;
    /** The Forerunner 945 keeps one character less of a waypoint's name than of a course's. */
    public static final int MAX_WAYPOINT_NAME_BYTES = 31;
    public static final String PRODUCT_NAME = "OffGrid Courses";

    /** The converted course, with the figures the screen shows. */
    public static final class Course {
        @NonNull public final String name;
        @NonNull public final List<CourseFile.Point> points;
        public final double distanceM;
        public final double ascentM;
        public final double descentM;
        public final boolean hasElevation;
        /** Heights are missing on too long a part of the line, so climb is not counted at all. */
        public final boolean heightsIncomplete;
        public final long seconds;
        /** Drawn by hand (a route, or points far apart), so turn instructions make sense. */
        public final boolean drawn;
        /** Turns found along the line, whether or not they are included. */
        public final int turnsFound;
        /** Turns and named points that go into the file, in order along the course. */
        @NonNull public final List<CourseFile.CoursePoint> coursePoints;
        /** Which of the offered named points lie on this course, by their position in the list given. */
        @NonNull public final List<Integer> onRoute;
        /** For each of {@link #onRoute}: how far along the course it lies, in metres. */
        @NonNull public final List<Double> onRouteAlongM;

        Course(@NonNull final String name, @NonNull final List<CourseFile.Point> points, final double distanceM,
               final double ascentM, final double descentM, final boolean hasElevation, final boolean heightsIncomplete, final long seconds,
               final boolean drawn, final int turnsFound, @NonNull final List<CourseFile.CoursePoint> coursePoints,
               @NonNull final List<Integer> onRoute, @NonNull final List<Double> onRouteAlongM) {
            this.name = name;
            this.points = points;
            this.distanceM = distanceM;
            this.ascentM = ascentM;
            this.descentM = descentM;
            this.hasElevation = hasElevation;
            this.heightsIncomplete = heightsIncomplete;
            this.seconds = seconds;
            this.drawn = drawn;
            this.turnsFound = turnsFound;
            this.coursePoints = coursePoints;
            this.onRoute = onRoute;
            this.onRouteAlongM = onRouteAlongM;
        }

        @NonNull
        public byte[] toFit() {
            return CourseFile.build(name, PRODUCT_NAME, points, (int) Math.round(ascentM), (int) Math.round(descentM), coursePoints);
        }
    }

    private CourseBuilder() {
    }

    /**
     * The course name: the track's or route's own name, else the file name without extension.
     * The GPX metadata name is never used, because map apps put the source there, not the trail.
     */
    @NonNull
    public static String courseName(@NonNull final GpxFile.Item item, @Nullable final String fileName) {
        String name = item.name != null ? item.name.trim() : "";
        if (name.isEmpty() && fileName != null) {
            name = fileName.trim();
            final int dot = name.lastIndexOf('.');
            if (dot > 0) {
                name = name.substring(0, dot);
            }
        }
        if (name.isEmpty()) {
            name = item.kind == GpxFile.Kind.ROUTE ? "Route" : "Track";
        }
        return shorten(name, MAX_NAME_BYTES);
    }

    /**
     * Default names for every track and route of a file. Those without a name of their own take
     * the file name; when several do, they are numbered " 1", " 2", … and the file name is
     * shortened first so the number always fits in what the watch shows.
     */
    @NonNull
    public static List<String> defaultNames(@NonNull final List<GpxFile.Item> items, @Nullable final String fileName) {
        int unnamed = 0;
        for (final GpxFile.Item item : items) {
            if (!hasOwnName(item)) {
                unnamed++;
            }
        }
        final List<String> names = new ArrayList<>(items.size());
        // Room for the longest number, so every numbered name starts the same.
        final int room = MAX_NAME_BYTES - (" " + unnamed).length();
        int number = 0;
        for (final GpxFile.Item item : items) {
            if (hasOwnName(item) || unnamed < 2) {
                names.add(courseName(item, fileName));
            } else {
                number++;
                names.add(shorten(courseName(item, fileName), room) + " " + number);
            }
        }
        return names;
    }

    private static boolean hasOwnName(final GpxFile.Item item) {
        return item.name != null && !item.name.trim().isEmpty();
    }

    /** Cuts a string to at most maxBytes of UTF-8 without splitting a character. */
    @NonNull
    public static String shorten(@NonNull final String s, final int maxBytes) {
        if (s.getBytes(StandardCharsets.UTF_8).length <= maxBytes) {
            return s;
        }
        final StringBuilder sb = new StringBuilder();
        int bytes = 0;
        int i = 0;
        while (i < s.length()) {
            final int cp = s.codePointAt(i);
            final int size = new String(Character.toChars(cp)).getBytes(StandardCharsets.UTF_8).length;
            if (bytes + size > maxBytes) {
                break;
            }
            sb.appendCodePoint(cp);
            bytes += size;
            i += Character.charCount(cp);
        }
        return sb.toString().trim();
    }

    /**
     * @param breakMinutesPerHour added on top of the walking time, 0 for none
     * @param startUnixMillis     the course's start time; the watch uses times only relative to it
     */
    @NonNull
    public static Course build(@NonNull final GpxFile.Item item, @NonNull final String name, @NonNull final Pace pace,
                               final int breakMinutesPerHour, final long startUnixMillis) {
        return build(item, name, pace, breakMinutesPerHour, startUnixMillis, false, java.util.Collections.<CoursePoints.Named>emptyList());
    }

    /**
     * @param withTurns include turn instructions on a drawn route
     * @param named     waypoints offered as named points; those on the route go into the course
     */
    @NonNull
    public static Course build(@NonNull final GpxFile.Item item, @NonNull final String name, @NonNull final Pace pace,
                               final int breakMinutesPerHour, final long startUnixMillis,
                               final boolean withTurns, @NonNull final List<CoursePoints.Named> named) {
        return build(item, name, pace, breakMinutesPerHour, startUnixMillis, withTurns, false, named);
    }

    /**
     * @param withTurns      include turn instructions on a drawn route
     * @param withTrackTurns include them on any other track too; off by default, since a
     *                       recording's small bends give many needless turns
     * @param named          waypoints offered as named points; those on the route go into the course
     */
    @NonNull
    public static Course build(@NonNull final GpxFile.Item item, @NonNull final String name, @NonNull final Pace pace,
                               final int breakMinutesPerHour, final long startUnixMillis,
                               final boolean withTurns, final boolean withTrackTurns,
                               @NonNull final List<CoursePoints.Named> named) {
        final List<GpxFile.Point> kept = new ArrayList<>(item.points.size());
        final List<Double> steps = new ArrayList<>(item.points.size());
        for (final GpxFile.Point p : Heights.fill(item.points)) {
            if (kept.isEmpty()) {
                kept.add(p);
                steps.add(0.0);
                continue;
            }
            final GpxFile.Point prev = kept.get(kept.size() - 1);
            final double d = Geo.distance(prev.latitude, prev.longitude, p.latitude, p.longitude);
            if (d >= MIN_STEP_M) {
                kept.add(p);
                steps.add(d);
            }
        }
        if (kept.size() < 2) {
            throw new IllegalArgumentException("A course needs at least two separate points");
        }
        final int n = kept.size();

        boolean hasElevation = true;
        for (final GpxFile.Point p : kept) {
            hasElevation &= p.hasElevation();
        }
        final boolean heightsIncomplete = !hasElevation && Heights.incomplete(kept);
        final double[] climb = new double[n];
        final double[] descent = new double[n];
        double ascentTotal = 0;
        double descentTotal = 0;
        if (hasElevation) {
            double ref = kept.get(0).elevation;
            for (int k = 1; k < n; k++) {
                final double diff = kept.get(k).elevation - ref;
                if (diff >= ELEVATION_THRESHOLD_M) {
                    climb[k] = diff;
                    ascentTotal += diff;
                    ref = kept.get(k).elevation;
                } else if (diff <= -ELEVATION_THRESHOLD_M) {
                    descent[k] = -diff;
                    descentTotal -= diff;
                    ref = kept.get(k).elevation;
                }
            }
        }

        double distance = 0;
        final double[] effort = new double[n];
        double effortTotal = 0;
        for (int k = 1; k < n; k++) {
            distance += steps.get(k);
            effort[k] = pace.effort(steps.get(k), climb[k], descent[k]);
            effortTotal += effort[k];
        }
        final double totalSeconds = pace.seconds(distance, ascentTotal, descentTotal) * (1.0 + breakMinutesPerHour / 60.0);

        final long start = FitWriter.fitTime(startUnixMillis);
        final double[] along = new double[n];
        for (int k = 1; k < n; k++) {
            along[k] = along[k - 1] + steps.get(k);
        }
        // The points that go to the watch, how far along each lies, and the time at every point kept.
        final List<CourseFile.Point> points = new ArrayList<>(n);
        final double[] pointAlong = new double[n];
        final long[] clock = new long[n];
        double cumulativeEffort = 0;
        long previousTime = start - 1;
        for (int k = 0; k < n; k++) {
            if (k > 0) {
                cumulativeEffort += effort[k];
            }
            final double share = effortTotal > 0 ? cumulativeEffort / effortTotal : (double) k / (n - 1);
            long time = start + Math.round(totalSeconds * share);
            if (time <= previousTime) {
                // Every record moves forward in time. A few close points may run ahead of the clock;
                // with many, some are left out, or the whole course would take too long.
                if (previousTime + 1 - time > MAX_LAG_S && k < n - 1) {
                    clock[k] = previousTime;
                    continue;
                }
                time = previousTime + 1;
            }
            clock[k] = time;
            pointAlong[points.size()] = along[k];
            previousTime = time;
            final GpxFile.Point p = kept.get(k);
            points.add(new CourseFile.Point(
                    FitWriter.semicircles(p.latitude),
                    FitWriter.semicircles(p.longitude),
                    time,
                    Math.round(along[k] * 100.0),
                    hasElevation ? p.elevation : Double.NaN));
        }
        final long seconds = points.get(points.size() - 1).time - start;

        // Turns and named points, in order along the course.
        final boolean drawn = CoursePoints.isDrawn(item.kind, distance, n);
        final List<CourseFile.CoursePoint> coursePoints = new ArrayList<>();
        final List<CoursePoints.Turn> turns = CoursePoints.turns(kept, along);
        final int turnsFound = turns.size();
        if (drawn ? withTurns : withTrackTurns) {
            for (final CoursePoints.Turn t : turns) {
                final GpxFile.Point p = kept.get(t.index);
                coursePoints.add(new CourseFile.CoursePoint(
                        FitWriter.semicircles(p.latitude), FitWriter.semicircles(p.longitude),
                        clock[t.index], Math.round(along[t.index] * 100.0), t.type, null));
            }
        }
        final List<Integer> onRoute = new ArrayList<>();
        final List<Double> onRouteAlongM = new ArrayList<>();
        for (int i = 0; i < named.size(); i++) {
            final CoursePoints.Named w = named.get(i);
            final CoursePoints.Placed placed = CoursePoints.place(w.latitude, w.longitude, kept, along);
            if (placed == null) {
                continue;
            }
            onRoute.add(i);
            onRouteAlongM.add(placed.distanceM);
            coursePoints.add(new CourseFile.CoursePoint(
                    FitWriter.semicircles(w.latitude), FitWriter.semicircles(w.longitude),
                    timeAt(points, pointAlong, placed.distanceM), Math.round(placed.distanceM * 100.0),
                    CoursePoints.TYPE_GENERIC, CoursePoints.pointName(w.name)));
        }
        java.util.Collections.sort(coursePoints, (a, b) -> Long.compare(a.distanceCm, b.distanceCm));
        return new Course(name, points, distance, ascentTotal, descentTotal, hasElevation, heightsIncomplete, seconds,
                drawn, turnsFound, coursePoints, onRoute, onRouteAlongM);
    }

    /** The course time at a distance along it, between the times of the points either side. */
    private static long timeAt(final List<CourseFile.Point> points, final double[] along, final double distanceM) {
        for (int k = 1; k < points.size(); k++) {
            if (along[k] >= distanceM) {
                final double span = along[k] - along[k - 1];
                final double f = span > 0 ? (distanceM - along[k - 1]) / span : 0;
                final long t0 = points.get(k - 1).time;
                return t0 + Math.round(f * (points.get(k).time - t0));
            }
        }
        return points.get(points.size() - 1).time;
    }
}
