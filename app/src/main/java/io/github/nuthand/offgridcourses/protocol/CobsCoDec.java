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
import java.nio.BufferUnderflowException;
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
     * leave the decoder in a broken state: on any error the accumulated bytes
     * are discarded and decoding resumes with the next complete frame (frames
     * are self-delimiting via a leading and a trailing 0x00 byte). Note that a
     * decoded message that has not yet been retrieved is discarded as well.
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
     * This function removes the complete message from the internal buffer, if it could be decoded.
     */
    private void decode() {
        if (cobsDecodedMessage != null) {
            // packet is waiting, unable to parse more
            return;
        }
        if (byteBuffer.position() < 4) {
            // minimal payload length including the padding
            return;
        }
        if (0 != byteBuffer.get(byteBuffer.position() - 1))
            return; //no 0x00 at the end, hence no full packet
        byteBuffer.position(byteBuffer.position() - 1); //don't process the trailing 0
        byteBuffer.flip();
        if (0 != byteBuffer.get()) {
            // No 0x00 at the start - the accumulated bytes are not a valid frame
            // (the frame start was lost, e.g. a BLE notification was dropped).
            // Discard them instead of leaving the buffer in a broken state,
            // which would wedge the decoder until the app is restarted.
            PLog.w(TAG, "Received COBS data without leading 0x00, discarding " + (byteBuffer.limit() + 1) + " bytes");
            reset();
            return;
        }
        ByteBuffer decodedBytesBuffer = ByteBuffer.allocate(byteBuffer.limit()); //leading and trailing 0x00 bytes
        try {
            while (byteBuffer.hasRemaining()) {
                byte code = byteBuffer.get();
                if (code == 0) {
                    break;
                }
                int codeValue = code & 0xFF;
                int payloadSize = codeValue - 1;
                for (int i = 0; i < payloadSize; i++) {
                    decodedBytesBuffer.put(byteBuffer.get());
                }
                if (codeValue != 0xFF && byteBuffer.hasRemaining()) {
                    decodedBytesBuffer.put((byte) 0); // Append a zero byte after the payload
                }
            }
        } catch (final BufferUnderflowException e) {
            // The frame is truncated - a code byte claimed more payload bytes
            // than were actually received (e.g. a BLE notification was lost).
            // Discard the accumulated bytes; the next complete frame will
            // decode normally.
            PLog.w(TAG, "Received truncated COBS frame, discarding it");
            reset();
            return;
        }

        decodedBytesBuffer.flip();
        cobsDecodedMessage = new byte[decodedBytesBuffer.remaining()];
        decodedBytesBuffer.get(cobsDecodedMessage);
        byteBuffer.compact();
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
