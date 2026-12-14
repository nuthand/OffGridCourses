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

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Reads AlpineQuest's own route (.rte) and waypoint set (.set) files, the formats its Share button
 * sends. The layout was worked out from real files and checked against AlpineQuest's GPX export.
 * AlpineQuest's published description is reported to be out of date, so every part is read
 * strictly; anything unexpected is reported as an unknown layout, and the app then suggests
 * exporting to GPX instead.
 *
 * <p>Layout, all numbers big-endian:
 * <pre>
 * int   0x5050tt01      "PP", the file type tt (0x0c route, 0x0b set) and a version
 * int   header size     the content starts right after it
 * header: two entry lists: "lat", "lon", "sze" (and "dte") as longs, then the file's own,
 *         among them "name"
 * int   number of points or waypoints
 * each: an entry list (a waypoint's "name"), then a position:
 *       int size, int lon, int lat (1e-7 degrees), then tagged extras:
 *       'e' int elevation in millimetres, 't' long time in milliseconds
 * entry list: int count; per entry: int key length, key, int type, value
 *       (type 0 or more: UTF-8 text of that length; -2: a long); then int (unused), int -1
 * </pre>
 */
public final class AqReader {

    /** The file is AlpineQuest's, but not laid out as expected. */
    public static final class UnknownLayoutException extends Exception {
        public UnknownLayoutException(final String message) {
            super(message);
        }
    }

    public enum Kind { ROUTE, SET }

    static final int TYPE_ROUTE = 0x0c;
    static final int TYPE_SET = 0x0b;

    private static final int MAX_ITEMS = 1_000_000;
    private static final int MAX_ENTRIES = 256;
    private static final int MAX_TEXT_BYTES = 64 * 1024;
    private static final int MAX_POSITION_SIZE = 256;

    private AqReader() {
    }

    /** True if the bytes start like an AlpineQuest file. */
    public static boolean looksLikeAlpineQuest(@NonNull final byte[] bytes) {
        return bytes.length >= 4 && bytes[0] == 'P' && bytes[1] == 'P';
    }

    /** The kind the file says it is, or null for another AlpineQuest file type. */
    @Nullable
    public static Kind kindOf(@NonNull final byte[] bytes) {
        if (!looksLikeAlpineQuest(bytes)) {
            return null;
        }
        switch (bytes[2]) {
            case TYPE_ROUTE:
                return Kind.ROUTE;
            case TYPE_SET:
                return Kind.SET;
            default:
                return null;
        }
    }

    @NonNull
    public static GpxFile read(@NonNull final byte[] bytes, @NonNull final Kind kind) throws UnknownLayoutException {
        try {
            return parse(bytes, kind);
        } catch (final RuntimeException e) {
            // Reading past the end and the like: a layout we do not know.
            throw new UnknownLayoutException("Unexpected layout: " + e);
        }
    }

    /** One entry list: the text and long values by key. */
    private static final class Entries {
        final List<String> keys = new ArrayList<>();
        final List<Object> values = new ArrayList<>();

        @Nullable
        String text(final String key) {
            final int i = keys.indexOf(key);
            return i >= 0 && values.get(i) instanceof String ? (String) values.get(i) : null;
        }

        @Nullable
        Long number(final String key) {
            final int i = keys.indexOf(key);
            return i >= 0 && values.get(i) instanceof Long ? (Long) values.get(i) : null;
        }
    }

    private static GpxFile parse(final byte[] bytes, final Kind kind) throws UnknownLayoutException {
        final ByteBuffer b = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN);
        b.getInt(); // magic, type and version, checked by kindOf
        final int headerSize = b.getInt();
        if (headerSize < 0 || 8L + headerSize + 4 > bytes.length) {
            throw new UnknownLayoutException("Header size " + headerSize);
        }
        final Entries header = entries(b);
        final Entries file = entries(b);
        if (b.position() != 8 + headerSize) {
            throw new UnknownLayoutException("Header ends at " + b.position() + ", expected " + (8 + headerSize));
        }
        final Long firstLat = header.number("lat");
        final Long firstLon = header.number("lon");
        final Long size = header.number("sze");

        final int n = b.getInt();
        if (n < 0 || n > MAX_ITEMS || (size != null && size != n)) {
            throw new UnknownLayoutException("Count " + n + ", header says " + size);
        }
        final List<GpxFile.Point> points = new ArrayList<>(n);
        final List<GpxFile.Waypoint> waypoints = new ArrayList<>();
        boolean allElevation = n > 0;
        for (int i = 0; i < n; i++) {
            final Entries own = entries(b);
            final GpxFile.Point p = position(b);
            if (i == 0 && firstLat != null && firstLon != null
                    && (Math.round(p.latitude * 1e7) != firstLat || Math.round(p.longitude * 1e7) != firstLon)) {
                throw new UnknownLayoutException("First position differs from the header");
            }
            allElevation &= p.hasElevation();
            points.add(p);
            waypoints.add(new GpxFile.Waypoint(clean(own.text("name")), p));
        }
        if (b.hasRemaining()) {
            throw new UnknownLayoutException(b.remaining() + " bytes left at the end");
        }
        if (kind == Kind.SET) {
            return new GpxFile(clean(file.text("name")), Collections.<GpxFile.Item>emptyList(), waypoints);
        }
        if (n == 0) {
            throw new UnknownLayoutException("Route without points");
        }
        final List<GpxFile.Point> routePoints = allElevation ? points : withoutElevation(points);
        final GpxFile.Item route = new GpxFile.Item(GpxFile.Kind.ROUTE, clean(file.text("name")), routePoints, 1);
        return new GpxFile(null, Collections.singletonList(route), Collections.<GpxFile.Waypoint>emptyList());
    }

    /** A course needs elevation at every point or none: partial heights are dropped. */
    private static List<GpxFile.Point> withoutElevation(final List<GpxFile.Point> points) {
        final List<GpxFile.Point> out = new ArrayList<>(points.size());
        for (final GpxFile.Point p : points) {
            out.add(new GpxFile.Point(p.latitude, p.longitude, Double.NaN));
        }
        return out;
    }

    private static Entries entries(final ByteBuffer b) throws UnknownLayoutException {
        final int count = b.getInt();
        if (count < 0 || count > MAX_ENTRIES) {
            throw new UnknownLayoutException("Entry count " + count);
        }
        final Entries e = new Entries();
        for (int i = 0; i < count; i++) {
            final String key = text(b, b.getInt());
            final int type = b.getInt();
            if (type >= 0) {
                e.keys.add(key);
                e.values.add(text(b, type));
            } else if (type == -2) {
                e.keys.add(key);
                e.values.add(b.getLong());
            } else {
                throw new UnknownLayoutException("Entry " + key + " of unknown type " + type);
            }
        }
        b.getInt(); // seen as 0, 1 or the entry count; its meaning is unknown and it is not needed
        final int end = b.getInt();
        if (end != -1) {
            throw new UnknownLayoutException("Entry list not closed by -1 but " + end);
        }
        return e;
    }

    private static GpxFile.Point position(final ByteBuffer b) throws UnknownLayoutException {
        final int size = b.getInt();
        if (size < 8 || size > MAX_POSITION_SIZE || size > b.remaining()) {
            throw new UnknownLayoutException("Position size " + size);
        }
        final int end = b.position() + size;
        final double lon = b.getInt() / 1e7;
        final double lat = b.getInt() / 1e7;
        if (lat < -90 || lat > 90 || lon < -180 || lon > 180) {
            throw new UnknownLayoutException("Position out of range");
        }
        double elevation = Double.NaN;
        // Tagged extras. An unknown tag ends the reading of extras; the rest of the position is skipped.
        tags:
        while (b.position() < end) {
            final byte tag = b.get();
            switch (tag) {
                case 'e':
                    if (end - b.position() < 4) {
                        throw new UnknownLayoutException("Short elevation");
                    }
                    elevation = b.getInt() / 1000.0;
                    break;
                case 't':
                    if (end - b.position() < 8) {
                        throw new UnknownLayoutException("Short time");
                    }
                    b.getLong();
                    break;
                default:
                    break tags;
            }
        }
        b.position(end);
        return new GpxFile.Point(lat, lon, elevation);
    }

    private static String text(final ByteBuffer b, final int length) throws UnknownLayoutException {
        if (length < 0 || length > MAX_TEXT_BYTES || length > b.remaining()) {
            throw new UnknownLayoutException("Text length " + length);
        }
        final byte[] s = new byte[length];
        b.get(s);
        return new String(s, StandardCharsets.UTF_8);
    }

    @Nullable
    private static String clean(@Nullable final String s) {
        if (s == null) {
            return null;
        }
        final String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
