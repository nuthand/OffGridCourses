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


import java.nio.BufferOverflowException;
import java.nio.ByteBuffer;

public class CobsCoDec {
    private static final String TAG = "Cobs";

    private final ByteBuffer byteBuffer;
    private byte[] cobsDecodedMessage;

    public CobsCoDec() {
        this(10_000);
    }

    public CobsCoDec(final int bufferSize) {
        byteBuffer = ByteBuffer.allocate(bufferSize);
    }

    /**
     * Accumulates received bytes in a local buffer and attempts to parse it.
     * A malformed or truncated frame (e.g. a lost BLE notification) must never
     * leave the decoder in a broken state: a damaged frame is discarded and
     * decoding resumes with the next complete frame (frames are
     * self-delimiting via a leading and a trailing 0x00 byte).
     */
    public void receivedBytes(byte[] bytes) {
        if (bytes == null) {
            return;
        }
        try {
            byteBuffer.put(bytes);
            decode();
        } catch (final BufferOverflowException e) {
            PLog.w(TAG, "COBS buffer full, resetting decoder");
            reset();
        }
    }

    public byte[] retrieveMessage() {
        final byte[] resultPacket = cobsDecodedMessage;
        cobsDecodedMessage = null;
        return resultPacket;
    }

    /**
     * COBS decoding algorithm variant, which relies on a leading and a trailing 0 byte (the former
     * is not part of default implementations).
     * Takes the first complete frame from the internal buffer, wherever the notifications were
     * split: what follows it stays for the next call. A damaged frame is skipped.
     */
    private void decode() {
        while (cobsDecodedMessage == null) {
            final byte[] data = byteBuffer.array();
            final int size = byteBuffer.position();
            int start = 0;
            while (start < size && data[start] != 0) {
                start++;
            }
            if (start > 0) {
                // The frame start was lost, e.g. a BLE notification was dropped.
                PLog.w(TAG, "Received COBS data without leading 0x00, discarding " + start + " bytes");
            }
            // Of several zeros in a row, the last is the start of a frame; the others ended one.
            while (start + 1 < size && data[start + 1] == 0) {
                start++;
            }
            int end = start + 1;
            while (end < size && data[end] != 0) {
                end++;
            }
            if (end >= size) {
                discard(start); // no 0x00 at the end yet, hence no full packet
                return;
            }
            cobsDecodedMessage = decodeFrame(data, start + 1, end);
            if (cobsDecodedMessage == null) {
                PLog.w(TAG, "Received truncated COBS frame, discarding it");
            }
            // The 0x00 at the end stays: if this frame lost its own end, it is the start of the next.
            discard(end);
        }
    }

    /** Removes bytes from the start of the buffer. */
    private void discard(final int count) {
        byteBuffer.flip();
        byteBuffer.position(Math.min(count, byteBuffer.limit()));
        byteBuffer.compact();
    }

    /**
     * The message in the bytes between a frame's two 0x00, or null if it is truncated: a code byte
     * claims more payload bytes than were received.
     */
    private static byte[] decodeFrame(final byte[] data, final int from, final int to) {
        final ByteBuffer decoded = ByteBuffer.allocate(to - from);
        int i = from;
        while (i < to) {
            final int codeValue = data[i++] & 0xFF;
            final int payloadSize = codeValue - 1;
            if (i + payloadSize > to) {
                return null;
            }
            decoded.put(data, i, payloadSize);
            i += payloadSize;
            if (codeValue != 0xFF && i < to) {
                decoded.put((byte) 0); // Append a zero byte after the payload
            }
        }
        decoded.flip();
        final byte[] message = new byte[decoded.remaining()];
        decoded.get(message);
        return message;
    }

    private void reset() {
        cobsDecodedMessage = null;
        byteBuffer.clear();
    }

    // this implementation of COBS relies on a leading and a trailing 0 byte (the former is not part of default implementations)
    public static byte[] encode(byte[] data) {
        ByteBuffer encodedBytesBuffer = ByteBuffer.allocate((data.length * 2) + 2); // Maximum expansion

        encodedBytesBuffer.put((byte) 0);// Garmin initial padding
        ByteBuffer buffer = ByteBuffer.wrap(data);

        boolean lastByteWasZero = false;

        while (buffer.position() < buffer.limit()) {
            int startPos = buffer.position();
            int zeroIndex = buffer.position();

            while (buffer.hasRemaining() && buffer.get() != 0) {
                zeroIndex++;
            }

            lastByteWasZero = buffer.position() > zeroIndex;

            int payloadSize = zeroIndex - startPos;

            while (payloadSize >= 0xFE) {
                encodedBytesBuffer.put((byte) 0xFF); // Maximum payload size indicator
                encodedBytesBuffer.put(data, startPos, 0xFE);
                payloadSize -= 0xFE;
                startPos += 0xFE;
            }

            encodedBytesBuffer.put((byte) (payloadSize + 1));
            encodedBytesBuffer.put(data, startPos, payloadSize);
        }

        if (lastByteWasZero) {
            encodedBytesBuffer.put((byte) 0x01);
        }

        encodedBytesBuffer.put((byte) 0); // Append a zero byte to indicate end of encoding
        encodedBytesBuffer.flip();

        byte[] encodedBytes = new byte[encodedBytesBuffer.remaining()];
        encodedBytesBuffer.get(encodedBytes);

        return encodedBytes;
    }

}
