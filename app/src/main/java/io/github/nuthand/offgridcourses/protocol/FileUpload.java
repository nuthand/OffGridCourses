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

/**
 * Uploads one file to the watch, following Gadgetbridge's FileTransferHandler: CREATE_FILE, then
 * UPLOAD_REQUEST for the index the watch assigns, then FILE_TRANSFER_DATA chunks, each sent after
 * the watch confirms the previous one, and finally a SYNC_COMPLETE system event.
 */
public final class FileUpload {
    private static final String TAG = "Upload";

    public interface Sender {
        void send(@NonNull String task, @NonNull byte[] message);
    }

    public interface Listener {
        void onProgress(int sentBytes, int totalBytes);

        /** @param error null on success, otherwise the watch's reason, for example "NO_SPACE" */
        void onFinished(boolean success, @Nullable String error);
    }

    private static final String[] CREATE_STATUS = {"OK", "DUPLICATE", "NO_SPACE", "UNSUPPORTED", "NO_SLOTS", "NO_SPACE_FOR_TYPE"};
    private static final String[] UPLOAD_STATUS = {"OK", "INDEX_UNKNOWN", "INDEX_NOT_WRITEABLE", "NO_SPACE_LEFT", "INVALID", "NOT_READY", "CRC_INCORRECT"};
    private static final String[] TRANSFER_STATUS = {"OK", "RESEND", "ABORT", "CRC_MISMATCH", "OFFSET_MISMATCH", "SYNC_PAUSED"};

    private final byte[] data;
    private final int dataType;
    private final int subType;
    private final int chunkSize;
    private final Sender sender;
    private final Listener listener;

    private int fileIndex = -1;
    private int position;
    private int runningCrc;
    private boolean finished;

    /**
     * @param maxPacketSize the watch's maximum GFDI packet size from its device information; each
     *                      chunk carries 13 bytes of framing, as in Gadgetbridge
     */
    public FileUpload(@NonNull final byte[] data, final int dataType, final int subType, final int maxPacketSize,
                      @NonNull final Sender sender, @NonNull final Listener listener) {
        this.data = data;
        this.dataType = dataType;
        this.subType = subType;
        this.chunkSize = Math.max(16, maxPacketSize - 13);
        this.sender = sender;
        this.listener = listener;
    }

    public boolean isFinished() {
        return finished;
    }

    public void start() {
        PLog.i(TAG, "Creating file of " + data.length + " bytes, type " + dataType + "/" + subType);
        sender.send("create file", createFileMessage(data.length, dataType, subType, new java.util.Random().nextLong()));
    }

    @NonNull
    static byte[] createFileMessage(final int size, final int dataType, final int subType, final long fileId) {
        return new Gfdi.Writer(Gfdi.CREATE_FILE)
                .writeInt(size)
                .writeByte(dataType)
                .writeByte(subType)
                .writeShort(0)      // file index: the watch assigns one
                .writeByte(0)       // reserved
                .writeByte(0)       // sub type mask
                .writeShort(0xFFFF) // number mask
                .writeShort(0)      // path length
                .writeLong(fileId)
                .build();
    }

    @NonNull
    static byte[] uploadRequestMessage(final int fileIndex, final int size) {
        return new Gfdi.Writer(Gfdi.UPLOAD_REQUEST)
                .writeShort(fileIndex)
                .writeInt(size)
                .writeInt(0) // data offset
                .writeShort(0) // CRC seed
                .build();
    }

    @NonNull
    static byte[] dataMessage(@NonNull final byte[] chunk, final int offset, final int crcAfterChunk) {
        return new Gfdi.Writer(Gfdi.FILE_TRANSFER_DATA, chunk.length + 16)
                .writeByte(0) // flags
                .writeShort(crcAfterChunk)
                .writeInt(offset)
                .writeBytes(chunk)
                .build();
    }

    /** True for the responses this upload is waiting for. */
    public boolean handles(final int originalType) {
        return !finished && (originalType == Gfdi.CREATE_FILE || originalType == Gfdi.UPLOAD_REQUEST
                || originalType == Gfdi.FILE_TRANSFER_DATA);
    }

    /** Handles the watch's response; the status byte has already been read. */
    public void onResponse(final int originalType, @NonNull final Gfdi.Status status, @NonNull final Gfdi.Message message) {
        if (status != Gfdi.Status.ACK) {
            fail(Gfdi.typeName(originalType) + " " + status);
            return;
        }
        switch (originalType) {
            case Gfdi.CREATE_FILE: {
                final int createStatus = message.readByte();
                if (createStatus != 0) {
                    fail("CREATE_FILE " + name(CREATE_STATUS, createStatus));
                    return;
                }
                fileIndex = message.readShort();
                PLog.i(TAG, "Watch created file index " + fileIndex);
                sender.send("upload request", uploadRequestMessage(fileIndex, data.length));
                break;
            }
            case Gfdi.UPLOAD_REQUEST: {
                final int uploadStatus = message.readByte();
                final int dataOffset = message.readInt();
                if (uploadStatus != 0) {
                    fail("UPLOAD_REQUEST " + name(UPLOAD_STATUS, uploadStatus));
                    return;
                }
                if (dataOffset != 0) {
                    fail("UPLOAD_REQUEST unexpected offset " + dataOffset);
                    return;
                }
                position = 0;
                runningCrc = 0;
                listener.onProgress(0, data.length);
                sendNextChunk();
                break;
            }
            case Gfdi.FILE_TRANSFER_DATA: {
                final int transferStatus = message.readByte();
                final int nextOffset = message.readInt();
                if (transferStatus != 0) {
                    fail("FILE_TRANSFER_DATA " + name(TRANSFER_STATUS, transferStatus));
                    return;
                }
                if (nextOffset >= data.length) {
                    PLog.i(TAG, "All " + data.length + " bytes confirmed, sending sync complete");
                    listener.onProgress(data.length, data.length);
                    sender.send("sync complete", Gfdi.systemEvent(Gfdi.SystemEvent.SYNC_COMPLETE, 0));
                    finished = true;
                    listener.onFinished(true, null);
                    return;
                }
                if (nextOffset != position) {
                    fail("FILE_TRANSFER_DATA offset " + nextOffset + ", expected " + position);
                    return;
                }
                listener.onProgress(position, data.length);
                sendNextChunk();
                break;
            }
            default:
                break;
        }
    }

    private void sendNextChunk() {
        final int size = Math.min(chunkSize, data.length - position);
        final byte[] chunk = new byte[size];
        System.arraycopy(data, position, chunk, 0, size);
        runningCrc = ChecksumCalculator.computeCrc(runningCrc, chunk, 0, size);
        final int offset = position;
        position += size;
        sender.send("data at " + offset, dataMessage(chunk, offset, runningCrc));
    }

    /** Ends the upload without waiting for the watch, for example on disconnect or timeout. */
    public void abort(@NonNull final String reason) {
        if (!finished) {
            fail(reason);
        }
    }

    private void fail(final String reason) {
        PLog.w(TAG, "Upload failed: " + reason);
        finished = true;
        listener.onFinished(false, reason);
    }

    private static String name(final String[] names, final int code) {
        return code >= 0 && code < names.length ? names[code] : Integer.toString(code);
    }
}
