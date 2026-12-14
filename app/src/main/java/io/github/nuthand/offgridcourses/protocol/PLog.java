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
package io.github.nuthand.offgridcourses.protocol;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Minimal logging facade so the protocol code has no Android logging dependency and can be unit
 * tested on the JVM. The app installs a sink that writes to the transfer log.
 */
public final class PLog {
    public enum Level { DEBUG, INFO, WARN, ERROR }

    public interface Sink {
        void log(@NonNull Level level, @NonNull String tag, @NonNull String message);
    }

    @Nullable
    private static volatile Sink sink;

    private PLog() {
    }

    public static void setSink(@Nullable final Sink newSink) {
        sink = newSink;
    }

    public static void d(final String tag, final String message) {
        log(Level.DEBUG, tag, message);
    }

    public static void i(final String tag, final String message) {
        log(Level.INFO, tag, message);
    }

    public static void w(final String tag, final String message) {
        log(Level.WARN, tag, message);
    }

    public static void e(final String tag, final String message) {
        log(Level.ERROR, tag, message);
    }

    private static void log(final Level level, final String tag, final String message) {
        final Sink s = sink;
        if (s != null) {
            s.log(level, tag, message);
        }
    }

    /** Upper-case hex without separators, as Gadgetbridge logs it, so logs can be compared. */
    @NonNull
    public static String hex(@Nullable final byte[] data) {
        if (data == null) {
            return "null";
        }
        final char[] digits = "0123456789ABCDEF".toCharArray();
        final StringBuilder sb = new StringBuilder(data.length * 2);
        for (final byte b : data) {
            sb.append(digits[(b >> 4) & 0x0f]).append(digits[b & 0x0f]);
        }
        return sb.toString();
    }
}
