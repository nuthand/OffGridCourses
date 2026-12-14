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

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import io.github.nuthand.offgridcourses.protocol.ChecksumCalculator;

/**
 * A small FIT file writer: definition and data messages in big-endian layout, a 14-byte header
 * and the file CRC. Field layouts follow Gadgetbridge's course files, which the Forerunner 945
 * accepts. Only the base types this app needs are supported.
 */
public final class FitWriter {
    /** FIT base types: the byte that goes into a field definition. */
    public static final int ENUM = 0x00;
    public static final int UINT8 = 0x02;
    public static final int STRING = 0x07;
    public static final int UINT16 = 0x84;
    public static final int SINT32 = 0x85;
    public static final int UINT32 = 0x86;
    public static final int UINT32Z = 0x8C;

    /** Seconds between the Unix epoch and the FIT epoch (1989-12-31 00:00 UTC). */
    public static final long FIT_EPOCH_OFFSET = 631065600L;

    private static final int PROTOCOL_VERSION = 0x10;
    private static final int PROFILE_VERSION = 21117;

    /** One field of a message: its number, size in bytes and base type. */
    public static final class Field {
        final int number;
        final int size;
        final int baseType;

        public Field(final int number, final int size, final int baseType) {
            this.number = number;
            this.size = size;
            this.baseType = baseType;
        }
    }

    private final ByteArrayOutputStream records = new ByteArrayOutputStream();

    /** Writes a definition message for a local message type. */
    public void define(final int localType, final int globalMessage, @NonNull final List<Field> fields) {
        records.write(0x40 | (localType & 0x0f));
        records.write(0); // reserved
        records.write(1); // big-endian
        records.write((globalMessage >> 8) & 0xff);
        records.write(globalMessage & 0xff);
        records.write(fields.size());
        for (final Field field : fields) {
            records.write(field.number);
            records.write(field.size);
            records.write(field.baseType);
        }
    }

    /**
     * Writes a data message. Values must match the definition's fields in order: Integer or Long
     * for numbers, String for strings (written as UTF-8, zero-padded to the field size).
     */
    public void data(final int localType, @NonNull final List<Field> fields, @NonNull final Object... values) {
        if (values.length != fields.size()) {
            throw new IllegalArgumentException("Expected " + fields.size() + " values, got " + values.length);
        }
        records.write(localType & 0x0f);
        for (int i = 0; i < values.length; i++) {
            final Field field = fields.get(i);
            final Object value = values[i];
            final ByteBuffer buf = ByteBuffer.allocate(field.size).order(ByteOrder.BIG_ENDIAN);
            if (field.baseType == STRING) {
                final byte[] bytes = ((String) value).getBytes(StandardCharsets.UTF_8);
                buf.put(bytes, 0, Math.min(bytes.length, field.size - 1)); // rest stays 0
            } else {
                final long v = ((Number) value).longValue();
                switch (field.size) {
                    case 1:
                        buf.put((byte) v);
                        break;
                    case 2:
                        buf.putShort((short) v);
                        break;
                    case 4:
                        buf.putInt((int) v);
                        break;
                    default:
                        throw new IllegalArgumentException("Unsupported field size " + field.size);
                }
            }
            records.write(buf.array(), 0, field.size);
        }
    }

    /** Size of a string field that holds the whole value plus its terminating zero. */
    public static int stringFieldSize(@NonNull final String value) {
        return Math.min(255, value.getBytes(StandardCharsets.UTF_8).length + 1);
    }

    @NonNull
    public static List<Field> fields(@NonNull final Field... fields) {
        final List<Field> list = new ArrayList<>(fields.length);
        for (final Field f : fields) {
            list.add(f);
        }
        return list;
    }

    /** Returns the complete file: header, records and CRC. */
    @NonNull
    public byte[] build() {
        final byte[] body = records.toByteArray();
        final ByteBuffer header = ByteBuffer.allocate(14).order(ByteOrder.LITTLE_ENDIAN);
        header.put((byte) 14);
        header.put((byte) PROTOCOL_VERSION);
        header.putShort((short) PROFILE_VERSION);
        header.putInt(body.length);
        header.put(".FIT".getBytes(StandardCharsets.US_ASCII));
        final int headerCrc = ChecksumCalculator.computeCrc(header.array(), 0, 12);
        header.putShort((short) headerCrc);

        final ByteBuffer file = ByteBuffer.allocate(14 + body.length + 2).order(ByteOrder.LITTLE_ENDIAN);
        file.put(header.array());
        file.put(body);
        final int crc = ChecksumCalculator.computeCrc(file.array(), 0, 14 + body.length);
        file.putShort((short) crc);
        return file.array();
    }

    /** Degrees to FIT semicircles. */
    public static int semicircles(final double degrees) {
        return (int) Math.round(degrees * (2147483648.0 / 180.0));
    }

    /** A Unix time in milliseconds as FIT seconds. */
    public static long fitTime(final long unixMillis) {
        return unixMillis / 1000L - FIT_EPOCH_OFFSET;
    }
}
