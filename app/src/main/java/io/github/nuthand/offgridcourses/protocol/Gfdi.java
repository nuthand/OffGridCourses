/*  Copyright (C) 2024-2026 Daniele Gobbetti, José Rebelo, Thomas Kuehne
    Copyright (C) 2026 OffGrid Courses contributors

    This file is part of OffGrid Courses. It was ported from Gadgetbridge
    (https://codeberg.org/Freeyourgadget/Gadgetbridge) and modified: Gadgetbridge
    dependencies were removed and the code was trimmed to what this app needs.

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

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * GFDI message framing: [length u16][type u16][payload][crc u16], little-endian, where the length
 * includes itself and the CRC. Based on Gadgetbridge's GFDIMessage, MessageReader and MessageWriter.
 */
public final class Gfdi {
    private Gfdi() {
    }

    /** Message type ids. Only the ones this app sends, answers or recognises are listed. */
    public static final int RESPONSE = 5000;
    public static final int DOWNLOAD_REQUEST = 5002;
    public static final int UPLOAD_REQUEST = 5003;
    public static final int FILE_TRANSFER_DATA = 5004;
    public static final int CREATE_FILE = 5005;
    public static final int FILE_AVAILABLE = 5009;
    public static final int WEATHER_REQUEST = 5014;
    public static final int BATTERY_STATUS = 5023;
    public static final int DEVICE_INFORMATION = 5024;
    public static final int DEVICE_SETTINGS = 5026;
    public static final int SYSTEM_EVENT = 5030;
    public static final int SUPPORTED_FILE_TYPES_REQUEST = 5031;
    public static final int SYNCHRONIZATION = 5037;
    public static final int PROTOBUF_REQUEST = 5043;
    public static final int PROTOBUF_RESPONSE = 5044;
    public static final int CONFIGURATION = 5050;
    public static final int CURRENT_TIME_REQUEST = 5052;
    public static final int AUTH_NEGOTIATION = 5101;

    /** Response status codes, by ordinal. */
    public enum Status {
        ACK,
        NAK,
        UNSUPPORTED,
        DECODE_ERROR,
        CRC_ERROR,
        LENGTH_ERROR;

        @NonNull
        public static Status fromCode(final int code) {
            final Status[] values = values();
            if (code >= 0 && code < values.length) {
                return values[code];
            }
            throw new IllegalArgumentException("Unknown status code " + code);
        }
    }

    /** System event types, by ordinal, from Gadgetbridge's SystemEventMessage. */
    public enum SystemEvent {
        SYNC_COMPLETE,
        SYNC_FAIL,
        FACTORY_RESET,
        PAIR_START,
        PAIR_COMPLETE,
        PAIR_FAIL,
        HOST_DID_ENTER_FOREGROUND,
        HOST_DID_ENTER_BACKGROUND,
        SYNC_READY,
        NEW_DOWNLOAD_AVAILABLE,
        DEVICE_SOFTWARE_UPDATE,
        DEVICE_DISCONNECT,
        TUTORIAL_COMPLETE,
        SETUP_WIZARD_START,
        SETUP_WIZARD_COMPLETE,
        SETUP_WIZARD_SKIPPED,
        TIME_UPDATED,
        TRIGGER_REBOOT
    }

    @NonNull
    public static String typeName(final int type) {
        switch (type) {
            case RESPONSE: return "RESPONSE";
            case DOWNLOAD_REQUEST: return "DOWNLOAD_REQUEST";
            case UPLOAD_REQUEST: return "UPLOAD_REQUEST";
            case FILE_TRANSFER_DATA: return "FILE_TRANSFER_DATA";
            case CREATE_FILE: return "CREATE_FILE";
            case FILE_AVAILABLE: return "FILE_AVAILABLE";
            case WEATHER_REQUEST: return "WEATHER_REQUEST";
            case BATTERY_STATUS: return "BATTERY_STATUS";
            case DEVICE_INFORMATION: return "DEVICE_INFORMATION";
            case DEVICE_SETTINGS: return "DEVICE_SETTINGS";
            case SYSTEM_EVENT: return "SYSTEM_EVENT";
            case SUPPORTED_FILE_TYPES_REQUEST: return "SUPPORTED_FILE_TYPES_REQUEST";
            case SYNCHRONIZATION: return "SYNCHRONIZATION";
            case PROTOBUF_REQUEST: return "PROTOBUF_REQUEST";
            case PROTOBUF_RESPONSE: return "PROTOBUF_RESPONSE";
            case CONFIGURATION: return "CONFIGURATION";
            case CURRENT_TIME_REQUEST: return "CURRENT_TIME_REQUEST";
            case AUTH_NEGOTIATION: return "AUTH_NEGOTIATION";
            default: return Integer.toString(type);
        }
    }

    /** Builds one outgoing message. Call {@link #build()} to add the length and CRC. */
    public static final class Writer {
        private final ByteBuffer buffer;

        public Writer(final int type) {
            this(type, 1024);
        }

        public Writer(final int type, final int capacity) {
            buffer = ByteBuffer.allocate(capacity).order(ByteOrder.LITTLE_ENDIAN);
            buffer.putShort((short) 0); // length, filled in by build()
            buffer.putShort((short) type);
        }

        public Writer writeByte(final int value) {
            buffer.put((byte) value);
            return this;
        }

        public Writer writeShort(final int value) {
            buffer.putShort((short) value);
            return this;
        }

        public Writer writeInt(final int value) {
            buffer.putInt(value);
            return this;
        }

        public Writer writeLong(final long value) {
            buffer.putLong(value);
            return this;
        }

        public Writer writeBytes(final byte[] bytes) {
            buffer.put(bytes);
            return this;
        }

        /** A string prefixed with its UTF-8 length as one byte. */
        public Writer writeString(final String value) {
            final byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
            if (bytes.length > 255) {
                throw new IllegalArgumentException("Too long string");
            }
            buffer.put((byte) bytes.length);
            buffer.put(bytes);
            return this;
        }

        @NonNull
        public byte[] build() {
            final int length = buffer.position() + 2;
            buffer.putShort(0, (short) length);
            final byte[] withoutCrc = Arrays.copyOf(buffer.array(), buffer.position());
            final int crc = ChecksumCalculator.computeCrc(withoutCrc, 0, withoutCrc.length);
            final ByteBuffer out = ByteBuffer.allocate(length).order(ByteOrder.LITTLE_ENDIAN);
            out.put(withoutCrc);
            out.putShort((short) crc);
            return out.array();
        }
    }

    /** Generic response: [RESPONSE][original type][status]. */
    @NonNull
    public static byte[] status(final int originalType, final Status status) {
        return new Writer(RESPONSE).writeShort(originalType).writeByte(status.ordinal()).build();
    }

    @NonNull
    public static byte[] systemEvent(final SystemEvent event, final int value) {
        return new Writer(SYSTEM_EVENT).writeByte(event.ordinal()).writeByte(value).build();
    }

    @NonNull
    public static byte[] supportedFileTypesRequest() {
        return new Writer(SUPPORTED_FILE_TYPES_REQUEST).build();
    }

    /** One parsed incoming message. The payload starts right after the type. */
    public static final class Message {
        public final int type;
        public final byte[] raw;
        private final ByteBuffer payload;

        private Message(final int type, final byte[] raw, final ByteBuffer payload) {
            this.type = type;
            this.raw = raw;
            this.payload = payload;
        }

        /**
         * Parses and validates a decoded message. Returns null if the length or CRC is wrong.
         * Compressed type ids (high bit set, used by newer watches) are expanded as Gadgetbridge does.
         */
        @Nullable
        public static Message parse(@NonNull final byte[] data) {
            if (data.length < 6) {
                PLog.w("Gfdi", "Message too short: " + PLog.hex(data));
                return null;
            }
            final ByteBuffer buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
            final int length = Short.toUnsignedInt(buf.getShort(0));
            if (length != data.length) {
                PLog.w("Gfdi", "Invalid length " + length + " for " + data.length + " bytes: " + PLog.hex(data));
                return null;
            }
            final int crc = Short.toUnsignedInt(buf.getShort(length - 2));
            final int expected = ChecksumCalculator.computeCrc(data, 0, length - 2);
            if (crc != expected) {
                PLog.w("Gfdi", "Invalid CRC " + crc + ", expected " + expected + ": " + PLog.hex(data));
                return null;
            }
            buf.position(2);
            int type = Short.toUnsignedInt(buf.getShort());
            if ((type & 0x8000) != 0) {
                type = (type & 0xff) + 5000;
            }
            buf.limit(length - 2);
            return new Message(type, data, buf.slice().order(ByteOrder.LITTLE_ENDIAN));
        }

        public int remaining() {
            return payload.remaining();
        }

        public int readByte() {
            return Byte.toUnsignedInt(payload.get());
        }

        public int readShort() {
            return Short.toUnsignedInt(payload.getShort());
        }

        public int readInt() {
            return payload.getInt();
        }

        public long readLong() {
            return payload.getLong();
        }

        public byte[] readBytes(final int size) {
            final byte[] bytes = new byte[size];
            payload.get(bytes);
            return bytes;
        }

        /** A string prefixed with its length as one byte. */
        public String readString() {
            return new String(readBytes(readByte()), StandardCharsets.UTF_8);
        }
    }
}
