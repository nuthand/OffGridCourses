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
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Coordinates typed or pasted by hand: degrees (decimal, or degrees with minutes and seconds) and
 * the Swiss grid (LV95 or LV03). Results are WGS84 latitude and longitude.
 */
public final class Coordinates {

    public static final class LatLon {
        public final double latitude;
        public final double longitude;
        /** How the text gave it: 0 decimal degrees, 1 with minutes, 2 with seconds. */
        int detail;

        LatLon(final double latitude, final double longitude) {
            this.latitude = latitude;
            this.longitude = longitude;
        }

        @NonNull
        public static LatLon of(final double latitude, final double longitude) {
            return new LatLon(latitude, longitude);
        }

        @NonNull
        @Override
        public String toString() {
            return String.format(Locale.ROOT, "%.6f, %.6f", latitude, longitude);
        }
    }

    private Coordinates() {
    }

    // ---- Degrees ----

    /** A number with a decimal point; commas are turned into points first where they are decimals. */
    private static final String NUM = "(\\d+(?:\\.\\d+)?)";
    private static final String HEMI = "([NSEWO])";
    /** A minus sign counts only at the start of a part, so a dash between two parts is not one. */
    private static final String DMS_BODY =
            "((?:(?<![^\\s,;/|NSEWOnsewo])-)?\\d+(?:\\.\\d+)?)" + "\\s*[°º]\\s*(?:" + NUM + "\\s*['′’]\\s*)?(?:" + NUM + "\\s*(?:[\"″”]|'')\\s*)?";
    private static final String DEC_BODY = "([+-]?\\d+(?:\\.\\d+)?)\\s*[°º]?\\s*";
    /** Letters before each number ("N 47.7 E 12.0"), or after it ("47.7 N 12.0 E"); never mixed. */
    private static final Pattern DMS_BEFORE = Pattern.compile(HEMI + "?\\s*" + DMS_BODY + "()", Pattern.CASE_INSENSITIVE);
    private static final Pattern DMS_AFTER = Pattern.compile("()" + DMS_BODY + HEMI + "?", Pattern.CASE_INSENSITIVE);
    private static final Pattern DEC_BEFORE = Pattern.compile(HEMI + "?\\s*" + DEC_BODY + "()", Pattern.CASE_INSENSITIVE);
    private static final Pattern DEC_AFTER = Pattern.compile("()" + DEC_BODY + HEMI + "?", Pattern.CASE_INSENSITIVE);

    /** What the letter O stands for: east in German and Dutch, west in French, Spanish and Italian. */
    public enum LetterO { EAST, WEST, UNKNOWN }

    /** The meaning of O in a language; in others, such as English, it says nothing. */
    @NonNull
    public static LetterO letterO(@NonNull final Locale locale) {
        switch (locale.getLanguage()) {
            case "de": // Ost
            case "nl": // Oost
                return LetterO.EAST;
            case "fr": // Ouest
            case "es": // Oeste
            case "it": // Ovest
            case "pt": // Oeste
            case "ca": // Oest
            case "gl": // Oeste
                return LetterO.WEST;
            default:
                return LetterO.UNKNOWN;
        }
    }

    /** {@link #parseDegrees(String, LetterO)} with O read as in the app's language. */
    @Nullable
    public static LatLon parseDegrees(@Nullable final String input) {
        return parseDegrees(input, letterO(Locale.getDefault()));
    }

    /**
     * Degrees: "47.71778, 12.03556", "47.71778 12.03556", "N 47.71778 E 12.03556",
     * "47°43'04" N 12°02'08" E", "47°43.067' N 12°02.133' E". Latitude first, unless the letters say
     * otherwise. Returns null when the text is not a position, also when it has an O and the
     * language does not say whether that is east or west: better none than a wrong one.
     */
    @Nullable
    public static LatLon parseDegrees(@Nullable final String input, @NonNull final LetterO letterO) {
        if (input == null) {
            return null;
        }
        // Apps use no-break and narrow spaces between the parts (AlpineQuest: 48.30″ N).
        String text = input.replace('\u00A0', ' ').replace('\u202F', ' ').replace('\u2009', ' ')
                .replace('\u2212', '-').trim();
        if (text.isEmpty()) {
            return null;
        }
        final boolean dms = text.matches("(?s).*[°º'′’\"″”].*");
        // A comma between digits is a decimal comma in degrees-minutes-seconds, and in decimal
        // degrees when the two numbers are separated by spaces or a semicolon ("47,7 12,0").
        if (dms || text.matches("^\\s*[NSEWOnsewo]?\\s*[+-]?\\d+,\\d+\\s*[NSEWOnsewo]?\\s*[;\\s]\\s*[NSEWOnsewo]?\\s*[+-]?\\d+,\\d+\\s*[NSEWOnsewo]?\\s*$")) {
            text = text.replaceAll("(\\d),(\\d)", "$1.$2");
        }
        final LatLon before = parseWith(text, dms, dms ? DMS_BEFORE : DEC_BEFORE, letterO);
        return before != null ? before : parseWith(text, dms, dms ? DMS_AFTER : DEC_AFTER, letterO);
    }

    @Nullable
    private static LatLon parseWith(final String text, final boolean dms, final Pattern pattern, final LetterO letterO) {
        final List<double[]> parts = new ArrayList<>(); // value, hemisphere: 0 none, 1 lat, 2 lon
        final Matcher m = pattern.matcher(text);
        int detail = 0;
        int end = 0;
        while (m.find() && parts.size() < 3) {
            if (!separatorOnly(text.substring(end, m.start()))) {
                return null;
            }
            end = m.end();
            if (m.end() == m.start()) {
                break;
            }
            double value = Double.parseDouble(m.group(2));
            final String hemi;
            if (dms) {
                final boolean negative = m.group(2).startsWith("-");
                value = Math.abs(value);
                if (m.group(3) != null) value += Double.parseDouble(m.group(3)) / 60.0;
                if (m.group(4) != null) value += Double.parseDouble(m.group(4)) / 3600.0;
                if (m.group(3) != null && Double.parseDouble(m.group(3)) >= 60) return null;
                if (m.group(4) != null && Double.parseDouble(m.group(4)) >= 60) return null;
                if (negative) value = -value;
                detail = Math.max(detail, m.group(4) != null ? 2 : m.group(3) != null ? 1 : 0);
                hemi = m.group(1) != null && !m.group(1).isEmpty() ? m.group(1) : m.group(5);
            } else {
                hemi = m.group(1) != null && !m.group(1).isEmpty() ? m.group(1) : m.group(3);
            }
            int axis = 0;
            if (hemi != null && !hemi.isEmpty()) {
                switch (Character.toUpperCase(hemi.charAt(0))) {
                    case 'S':
                        value = -Math.abs(value);
                        // fall through
                    case 'N':
                        axis = 1;
                        break;
                    case 'W':
                        value = -Math.abs(value);
                        // fall through
                    case 'E':
                        axis = 2;
                        break;
                    case 'O':
                        if (letterO == LetterO.UNKNOWN) {
                            return null;
                        }
                        if (letterO == LetterO.WEST) {
                            value = -Math.abs(value);
                        }
                        axis = 2;
                        break;
                    default:
                        break;
                }
            }
            parts.add(new double[]{value, axis});
        }
        if (parts.size() != 2 || !separatorOnly(text.substring(end))) {
            return null;
        }
        double lat = parts.get(0)[0];
        double lon = parts.get(1)[0];
        final int a0 = (int) parts.get(0)[1];
        final int a1 = (int) parts.get(1)[1];
        if (a0 == 2 || a1 == 1) {
            if (a0 == a1) {
                return null;
            }
            final double t = lat;
            lat = lon;
            lon = t;
        } else if (a0 != 0 && a0 == a1) {
            return null;
        }
        if (!valid(lat, lon)) {
            return null;
        }
        final LatLon result = new LatLon(lat, lon);
        result.detail = detail;
        return result;
    }

    private static boolean separatorOnly(final String s) {
        return s.matches("[\\s,;/|]*");
    }

    // ---- Swiss grid ----

    private static final Pattern GROUPED = Pattern.compile("\\d{1,3}(?:[ \u2009\u202F]\\d{3})+(?:\\.\\d+)?|\\d+(?:\\.\\d+)?");

    /**
     * Swiss grid coordinates, LV95 ("2 600 000 / 1 200 000") or LV03 ("600000 200000"), with or
     * without "E", "N", "Y", "X" labels and thousands separators. The east value is always the
     * larger one, so the order does not matter. Uses swisstopo's approximate formulas, accurate to
     * about a metre in Switzerland.
     */
    @Nullable
    public static LatLon parseSwiss(@Nullable final String input) {
        final double[] en = swissValues(input);
        return en == null ? null : swissToWgs84(en[0], en[1]);
    }

    /** LV95 when both values are a million or more, LV03 when both are below; otherwise null. */
    @Nullable
    public static LatLon swissToWgs84(final double east, final double north) {
        final double y;
        final double x;
        if (east >= 1_000_000 && north >= 1_000_000) {
            y = (east - 2_600_000) / 1e6;
            x = (north - 1_200_000) / 1e6;
        } else if (east < 1_000_000 && north < 1_000_000) {
            y = (east - 600_000) / 1e6;
            x = (north - 200_000) / 1e6;
        } else {
            return null;
        }
        final double lambda = 2.6779094 + 4.728982 * y + 0.791484 * y * x + 0.1306 * y * x * x - 0.0436 * y * y * y;
        final double phi = 16.9023892 + 3.238272 * x - 0.270978 * y * y - 0.002528 * x * x
                - 0.0447 * y * y * x - 0.0140 * x * x * x;
        final double lat = phi * 100 / 36;
        final double lon = lambda * 100 / 36;
        return valid(lat, lon) ? new LatLon(lat, lon) : null;
    }

    private static boolean valid(final double lat, final double lon) {
        return !Double.isNaN(lat) && !Double.isNaN(lon) && lat >= -90 && lat <= 90 && lon >= -180 && lon <= 180;
    }

    // ---- Entry in boxes ----

    /** The formats the Add waypoint sheet offers. */
    public enum Format { DECIMAL, DEG_MIN, DEG_MIN_SEC, SWISS }

    /**
     * What the boxes hold. For degrees: the hemisphere letters and the parts of latitude and
     * longitude (degrees; minutes; seconds, as the format has them). For the Swiss grid: east in
     * {@code a[0]} and north in {@code b[0]}; the letters are unused.
     */
    public static final class Parts {
        @NonNull public final String latHemi;
        @NonNull public final String lonHemi;
        @NonNull public final String[] a;
        @NonNull public final String[] b;

        public Parts(@NonNull final String latHemi, @NonNull final String lonHemi, @NonNull final String[] a, @NonNull final String[] b) {
            this.latHemi = latHemi;
            this.lonHemi = lonHemi;
            this.a = a;
            this.b = b;
        }

        /** Empty boxes for a format, with N and E chosen. */
        @NonNull
        public static Parts empty(@NonNull final Format format) {
            final int n = boxes(format);
            final String[] a = new String[n];
            final String[] b = new String[n];
            java.util.Arrays.fill(a, "");
            java.util.Arrays.fill(b, "");
            return new Parts("N", "E", a, b);
        }
    }

    /** Boxes per coordinate: 1 for decimal degrees and the Swiss grid, 2 with minutes, 3 with seconds. */
    public static int boxes(@NonNull final Format format) {
        switch (format) {
            case DEG_MIN:
                return 2;
            case DEG_MIN_SEC:
                return 3;
            default:
                return 1;
        }
    }

    /** A pasted or shared text, recognised: which format it is in and the boxes filled. */
    public static final class Detected {
        @NonNull public final Format format;
        @NonNull public final Parts parts;
        @NonNull public final LatLon position;

        Detected(@NonNull final Format format, @NonNull final Parts parts, @NonNull final LatLon position) {
            this.format = format;
            this.parts = parts;
            this.position = position;
        }
    }

    /** Recognises degrees (any of the three forms) or Swiss grid coordinates; null if neither. */
    @Nullable
    public static Detected detect(@Nullable final String text) {
        final LatLon d = parseDegrees(text);
        if (d != null) {
            final Format f = d.detail == 2 ? Format.DEG_MIN_SEC : d.detail == 1 ? Format.DEG_MIN : Format.DECIMAL;
            return new Detected(f, toParts(f, d.latitude, d.longitude), d);
        }
        final double[] en = swissValues(text);
        if (en != null && plausibleSwiss(en[0], en[1])) {
            final LatLon p = swissToWgs84(en[0], en[1]);
            if (p != null) {
                final Parts parts = new Parts("N", "E", new String[]{plain(en[0], 2)}, new String[]{plain(en[1], 2)});
                return new Detected(Format.SWISS, parts, p);
            }
        }
        return null;
    }

    /** Swiss grid numbers in the ranges the grids cover, so that "47.7 12.0" is never taken for them. */
    public static boolean plausibleSwiss(final double east, final double north) {
        final boolean lv95 = east >= 2_000_000 && east < 3_000_000 && north >= 1_000_000 && north < 1_500_000;
        final boolean lv03 = east >= 100_000 && east < 1_000_000 && north >= 10_000 && north < 500_000;
        return lv95 || lv03;
    }

    /** The boxes for a position in a format, rounded to within a metre or so (minutes to 3 decimals, as Garmin shows them). */
    @NonNull
    public static Parts toParts(@NonNull final Format format, final double lat, final double lon) {
        if (format == Format.SWISS) {
            final double[] en = wgs84ToSwiss(lat, lon);
            return new Parts("N", "E", new String[]{plain(Math.round(en[0]), 0)}, new String[]{plain(Math.round(en[1]), 0)});
        }
        return new Parts(lat < 0 ? "S" : "N", lon < 0 ? "W" : "E", degreeParts(format, Math.abs(lat)), degreeParts(format, Math.abs(lon)));
    }

    private static String[] degreeParts(final Format format, final double value) {
        switch (format) {
            case DEG_MIN: {
                long deg = (long) Math.floor(value);
                double min = round((value - deg) * 60, 3);
                if (min >= 60) {
                    deg++;
                    min = 0;
                }
                return new String[]{Long.toString(deg), plain(min, 3)};
            }
            case DEG_MIN_SEC: {
                long deg = (long) Math.floor(value);
                final double totalMin = (value - deg) * 60;
                long min = (long) Math.floor(totalMin);
                double sec = round((totalMin - min) * 60, 2);
                if (sec >= 60) {
                    min++;
                    sec = 0;
                }
                if (min >= 60) {
                    deg++;
                    min = 0;
                }
                return new String[]{Long.toString(deg), Long.toString(min), plain(sec, 2)};
            }
            default:
                return new String[]{plain(value, 6)};
        }
    }

    /** The position in the boxes, or null while they do not hold a valid one. */
    @Nullable
    public static LatLon fromParts(@NonNull final Format format, @NonNull final Parts parts) {
        if (format == Format.SWISS) {
            final double e = number(parts.a.length > 0 ? parts.a[0] : "");
            final double n = number(parts.b.length > 0 ? parts.b[0] : "");
            return Double.isNaN(e) || Double.isNaN(n) || !plausibleSwiss(e, n) ? null : swissToWgs84(e, n);
        }
        final double lat = degrees(parts.a, boxes(format), 90);
        final double lon = degrees(parts.b, boxes(format), 180);
        if (Double.isNaN(lat) || Double.isNaN(lon)) {
            return null;
        }
        final double la = parts.latHemi.equals("S") ? -lat : lat;
        final double lo = parts.lonHemi.equals("W") ? -lon : lon;
        return valid(la, lo) ? new LatLon(la, lo) : null;
    }

    /** Degrees from 1 to 3 boxes; minutes and seconds must be below 60, and only the last box may have decimals. */
    private static double degrees(final String[] boxes, final int count, final double max) {
        if (boxes.length < count) {
            return Double.NaN;
        }
        double value = 0;
        for (int i = 0; i < count; i++) {
            final double v = number(boxes[i]);
            if (Double.isNaN(v) || v < 0) {
                return Double.NaN;
            }
            if (i < count - 1 && v != Math.floor(v)) {
                return Double.NaN;
            }
            if (i > 0 && v >= 60) {
                return Double.NaN;
            }
            value += v / Math.pow(60, i);
        }
        return value <= max ? value : Double.NaN;
    }

    /** A typed number; spaces and apostrophes (thousands) are ignored, a comma is a decimal point. */
    static double number(final String s) {
        final String t = s.trim().replace(" ", "").replace("'", "").replace("’", "").replace('\u00A0', ' ').replace(" ", "").replace(',', '.');
        if (t.isEmpty() || !t.matches("\\d+(\\.\\d*)?|\\.\\d+")) {
            return Double.NaN;
        }
        return Double.parseDouble(t);
    }

    private static double round(final double v, final int decimals) {
        final double f = Math.pow(10, decimals);
        return Math.round(v * f) / f;
    }

    /** A number without trailing zeros, as a person would type it. */
    private static String plain(final double v, final int decimals) {
        return new java.math.BigDecimal(v).setScale(decimals, java.math.RoundingMode.HALF_UP)
                .stripTrailingZeros().toPlainString();
    }

    /** The two Swiss grid numbers in a text, east first, or null. */
    @Nullable
    static double[] swissValues(@Nullable final String input) {
        if (input == null) {
            return null;
        }
        final String text = input.replace("'", "").replace("’", "").replace('\u00A0', ' ');
        if (!text.matches("[\\s\\d.,;/:=EeNnXxYy\u2009\u202F-]*")) {
            return null;
        }
        final Matcher m = GROUPED.matcher(text);
        final List<Double> numbers = new ArrayList<>();
        while (m.find()) {
            numbers.add(Double.parseDouble(m.group().replaceAll("[ \u2009\u202F]", "")));
        }
        if (numbers.size() != 2) {
            return null;
        }
        return new double[]{Math.max(numbers.get(0), numbers.get(1)), Math.min(numbers.get(0), numbers.get(1))};
    }

    /** WGS84 to LV95 with swisstopo's approximate formulas, accurate to about a metre in Switzerland. */
    @NonNull
    public static double[] wgs84ToSwiss(final double lat, final double lon) {
        final double phi = (lat * 3600 - 169028.66) / 10000;
        final double lambda = (lon * 3600 - 26782.5) / 10000;
        final double east = 2600072.37 + 211455.93 * lambda - 10938.51 * lambda * phi - 0.36 * lambda * phi * phi
                - 44.54 * lambda * lambda * lambda;
        final double north = 1200147.07 + 308807.95 * phi + 3745.25 * lambda * lambda + 76.63 * phi * phi
                - 194.56 * lambda * lambda * phi + 119.79 * phi * phi * phi;
        return new double[]{east, north};
    }
}
