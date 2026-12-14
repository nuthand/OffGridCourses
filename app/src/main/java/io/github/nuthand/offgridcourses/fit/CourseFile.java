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

import static io.github.nuthand.offgridcourses.fit.FitWriter.ENUM;
import static io.github.nuthand.offgridcourses.fit.FitWriter.SINT32;
import static io.github.nuthand.offgridcourses.fit.FitWriter.STRING;
import static io.github.nuthand.offgridcourses.fit.FitWriter.UINT16;
import static io.github.nuthand.offgridcourses.fit.FitWriter.UINT32;
import static io.github.nuthand.offgridcourses.fit.FitWriter.UINT32Z;
import static io.github.nuthand.offgridcourses.fit.FitWriter.fields;

import androidx.annotation.NonNull;

import java.util.List;

import io.github.nuthand.offgridcourses.fit.FitWriter.Field;

/**
 * Builds a FIT course file with the same messages, fields and order as Gadgetbridge's
 * GpxRouteFileConverter: file_id, file_creator, course, lap, start event, records, stop event.
 * A unit test checks this against the exact file a Forerunner 945 accepted from Gadgetbridge.
 */
public final class CourseFile {
    /** Garmin's FIT manufacturer id, and the "development" product number Gadgetbridge uses. */
    private static final int MANUFACTURER_GARMIN = 1;
    private static final int PRODUCT_DEVELOPMENT = 65534;
    private static final int FILE_TYPE_COURSE = 6;

    private static final int MSG_FILE_ID = 0;
    private static final int MSG_FILE_CREATOR = 49;
    private static final int MSG_COURSE = 31;
    private static final int MSG_LAP = 19;
    private static final int MSG_EVENT = 21;
    private static final int MSG_RECORD = 20;
    private static final int MSG_COURSE_POINT = 32;

    private static final int EVENT_TIMER = 0;
    private static final int EVENT_TYPE_START = 0;
    private static final int EVENT_TYPE_STOP_DISABLE_ALL = 9;

    /** One course point, already converted: semicircles, FIT seconds, distance in centimetres. */
    public static final class Point {
        public final int latitude;
        public final int longitude;
        public final long time;
        public final long distanceCm;
        /** Metres, or NaN without elevation. */
        public final double altitude;

        public Point(final int latitude, final int longitude, final long time, final long distanceCm) {
            this(latitude, longitude, time, distanceCm, Double.NaN);
        }

        public Point(final int latitude, final int longitude, final long time, final long distanceCm, final double altitude) {
            this.latitude = latitude;
            this.longitude = longitude;
            this.time = time;
            this.distanceCm = distanceCm;
            this.altitude = altitude;
        }
    }

    /** A point the watch announces along the course: a turn, or a named place. */
    public static final class CoursePoint {
        public final int latitude;
        public final int longitude;
        public final long time;
        public final long distanceCm;
        public final int type;
        /** Null for turns. */
        public final String name;

        public CoursePoint(final int latitude, final int longitude, final long time, final long distanceCm,
                           final int type, final String name) {
            this.latitude = latitude;
            this.longitude = longitude;
            this.time = time;
            this.distanceCm = distanceCm;
            this.type = type;
            this.name = name;
        }
    }

    /** FIT altitude: uint16 with scale 5 and offset 500, so -500 to about 12600 m. */
    static int encodeAltitude(final double metres) {
        final long raw = Math.round((metres + 500.0) * 5.0);
        return (int) Math.max(0, Math.min(65534, raw));
    }

    private CourseFile() {
    }

    /**
     * @param name        the course name shown on the watch
     * @param productName the app name stored in the file (shown by some watches)
     * @param points      at least two points, in order, with increasing times
     */
    @NonNull
    public static byte[] build(@NonNull final String name, @NonNull final String productName, @NonNull final List<Point> points) {
        return build(name, productName, points, 0, 0);
    }

    /**
     * @param totalAscent  metres, for the lap summary
     * @param totalDescent metres, for the lap summary
     */
    @NonNull
    public static byte[] build(@NonNull final String name, @NonNull final String productName, @NonNull final List<Point> points,
                               final int totalAscent, final int totalDescent) {
        return build(name, productName, points, totalAscent, totalDescent, java.util.Collections.<CoursePoint>emptyList());
    }

    /**
     * @param coursePoints in order along the course; written after the stop event, as Gadgetbridge
     *                     does (the stop must come right after the records, or some watches freeze)
     */
    @NonNull
    public static byte[] build(@NonNull final String name, @NonNull final String productName, @NonNull final List<Point> points,
                               final int totalAscent, final int totalDescent, @NonNull final List<CoursePoint> coursePoints) {
        if (points.size() < 2) {
            throw new IllegalArgumentException("A course needs at least two points");
        }
        final Point first = points.get(0);
        final Point last = points.get(points.size() - 1);
        final long elapsedMs = (last.time - first.time) * 1000L;
        final FitWriter w = new FitWriter();

        final List<Field> fileId = fields(
                new Field(0, 1, ENUM),      // type
                new Field(1, 2, UINT16),    // manufacturer
                new Field(2, 2, UINT16),    // product
                new Field(4, 4, UINT32),    // time_created
                new Field(3, 4, UINT32Z),   // serial_number
                new Field(5, 2, UINT16),    // number
                new Field(8, FitWriter.stringFieldSize(productName), STRING)); // product_name
        w.define(0, MSG_FILE_ID, fileId);
        w.data(0, fileId, FILE_TYPE_COURSE, MANUFACTURER_GARMIN, PRODUCT_DEVELOPMENT, first.time, 1, 1, productName);

        final List<Field> creator = fields(new Field(0, 2, UINT16)); // software_version
        w.define(1, MSG_FILE_CREATOR, creator);
        w.data(1, creator, 1);

        final List<Field> course = fields(
                new Field(4, 1, ENUM),      // sport: generic
                new Field(5, FitWriter.stringFieldSize(name), STRING));
        w.define(2, MSG_COURSE, course);
        w.data(2, course, 0, name);

        final List<Field> lap = fields(
                new Field(3, 4, SINT32),    // start_position_lat
                new Field(4, 4, SINT32),    // start_position_long
                new Field(5, 4, SINT32),    // end_position_lat
                new Field(6, 4, SINT32),    // end_position_long
                new Field(253, 4, UINT32),  // timestamp
                new Field(254, 2, UINT16),  // message_index
                new Field(2, 4, UINT32),    // start_time
                new Field(25, 1, ENUM),     // sport
                new Field(9, 4, UINT32),    // total_distance, cm
                new Field(21, 2, UINT16),   // total_ascent
                new Field(22, 2, UINT16),   // total_descent
                new Field(7, 4, UINT32),    // total_elapsed_time, ms
                new Field(8, 4, UINT32));   // total_timer_time, ms
        w.define(3, MSG_LAP, lap);
        w.data(3, lap, first.latitude, first.longitude, last.latitude, last.longitude, first.time, 0, first.time, 0,
                last.distanceCm, totalAscent, totalDescent, elapsedMs, elapsedMs);

        final List<Field> event = fields(
                new Field(253, 4, UINT32),  // timestamp
                new Field(0, 1, ENUM),      // event
                new Field(4, 1, FitWriter.UINT8), // event_group
                new Field(1, 1, ENUM));     // event_type
        w.define(4, MSG_EVENT, event);
        w.data(4, event, first.time, EVENT_TIMER, 0, EVENT_TYPE_START);

        boolean withAltitude = true;
        for (final Point p : points) {
            withAltitude &= !Double.isNaN(p.altitude);
        }
        final List<Field> record = fields(
                new Field(253, 4, UINT32),  // timestamp
                new Field(0, 4, SINT32),    // position_lat
                new Field(1, 4, SINT32),    // position_long
                new Field(5, 4, UINT32));   // distance, cm
        if (withAltitude) {
            record.add(new Field(2, 2, UINT16)); // altitude, scale 5, offset 500
        }
        w.define(5, MSG_RECORD, record);
        for (final Point p : points) {
            if (withAltitude) {
                w.data(5, record, p.time, p.latitude, p.longitude, p.distanceCm, encodeAltitude(p.altitude));
            } else {
                w.data(5, record, p.time, p.latitude, p.longitude, p.distanceCm);
            }
        }

        // Gadgetbridge repeats the event definition before the stop event; kept for an identical file.
        w.define(4, MSG_EVENT, event);
        w.data(4, event, last.time, EVENT_TIMER, 0, EVENT_TYPE_STOP_DISABLE_ALL);

        if (!coursePoints.isEmpty()) {
            // Gadgetbridge's field order; turns have no name, named points one sized to the longest.
            final List<Field> turn = fields(
                    new Field(1, 4, UINT32),    // timestamp
                    new Field(2, 4, SINT32),    // position_lat
                    new Field(3, 4, SINT32),    // position_long
                    new Field(4, 4, UINT32),    // distance, cm
                    new Field(5, 1, ENUM),      // type
                    new Field(254, 2, UINT16)); // message_index
            int nameSize = 0;
            for (final CoursePoint c : coursePoints) {
                if (c.name != null) nameSize = Math.max(nameSize, FitWriter.stringFieldSize(c.name));
            }
            final List<Field> named = fields(
                    new Field(1, 4, UINT32),
                    new Field(2, 4, SINT32),
                    new Field(3, 4, SINT32),
                    new Field(4, 4, UINT32),
                    new Field(5, 1, ENUM),
                    new Field(6, Math.max(1, nameSize), STRING), // name
                    new Field(254, 2, UINT16));
            w.define(6, MSG_COURSE_POINT, turn);
            if (nameSize > 0) {
                w.define(7, MSG_COURSE_POINT, named);
            }
            int index = 0;
            for (final CoursePoint c : coursePoints) {
                if (c.name == null) {
                    w.data(6, turn, c.time, c.latitude, c.longitude, c.distanceCm, c.type, index++);
                } else {
                    w.data(7, named, c.time, c.latitude, c.longitude, c.distanceCm, c.type, c.name, index++);
                }
            }
        }
        return w.build();
    }
}
