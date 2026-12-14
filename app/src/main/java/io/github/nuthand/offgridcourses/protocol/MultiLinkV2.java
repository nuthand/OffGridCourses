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
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Garmin multi-link (protocol v2), ported from Gadgetbridge's CommunicatorV2 and trimmed to the
 * GFDI service. The watch multiplexes several services over one characteristic pair; each
 * registered service gets a one-byte handle, which prefixes every packet. Handles are assigned by
 * the watch per session and must be read from the registration reply, never hard-coded.
 */
public final class MultiLinkV2 implements GfdiLink {
    private static final String TAG = "MultiLink";

    /**
     * This app's multi-link client id. Each app has its own; "close all" only closes the caller's
     * channels, so Garmin Connect (and Gadgetbridge, which uses 2) are not disturbed.
     * ASCII "OGC" for OffGrid Courses.
     */
    public static final long CLIENT_ID = 0x4F4743L;

    private static final short SERVICE_GFDI = 1;

    // Request types, by ordinal, as in Gadgetbridge.
    private static final int REGISTER_ML_REQ = 0;
    private static final int REGISTER_ML_RESP = 1;
    private static final int CLOSE_HANDLE_REQ = 2;
    private static final int CLOSE_HANDLE_RESP = 3;
    private static final int CLOSE_ALL_REQ = 5;
    private static final int CLOSE_ALL_RESP = 6;

    private final GattWriter writer;
    private final Listener listener;
    private final boolean requestReliable;
    private final CobsCoDec cobsCoDec = new CobsCoDec();

    private int maxWriteSize = 20;
    @Nullable
    private Integer gfdiHandle;
    private boolean gfdiReliable;
    private boolean closingAll;
    private final Map<Integer, MlrCommunicator> mlrCommunicators = new HashMap<>();

    public MultiLinkV2(@NonNull final GattWriter writer, @NonNull final Listener listener, final boolean requestReliable) {
        this.writer = writer;
        this.listener = listener;
        this.requestReliable = requestReliable;
    }

    @Override
    public void start() {
        // Close anything left open by an earlier session of this app, then register GFDI when
        // the watch confirms.
        closingAll = true;
        writer.write("close all", closeAllServices());
    }

    @Override
    public void setMaxWriteSize(final int maxWriteSize) {
        this.maxWriteSize = maxWriteSize;
        for (final MlrCommunicator communicator : mlrCommunicators.values()) {
            communicator.setMaxPacketSize(maxWriteSize);
        }
    }

    @Override
    public void sendGfdi(@NonNull final String task, @NonNull final byte[] message) {
        final Integer handle = gfdiHandle;
        if (handle == null) {
            PLog.e(TAG, "Cannot send " + task + ": GFDI handle not set yet");
            return;
        }
        final byte[] payload = CobsCoDec.encode(message);
        final MlrCommunicator mlr = mlrCommunicators.get(handle);
        if (mlr != null) {
            mlr.sendMessage(task, payload);
            return;
        }
        final int chunk = maxWriteSize - 1;
        int position = 0;
        while (position < payload.length) {
            final int size = Math.min(chunk, payload.length - position);
            final byte[] packet = new byte[size + 1];
            packet[0] = (byte) (int) handle;
            System.arraycopy(payload, position, packet, 1, size);
            writer.write(task, packet);
            position += size;
        }
    }

    @Override
    public void onNotification(@NonNull final byte[] value) {
        if (value.length == 0) {
            return;
        }
        if ((value[0] & MlrCommunicator.MLR_FLAG_MASK) != 0) {
            // MLR packet - forward to the reliable communicator for its handle, keeping the flag.
            final int handle = ((value[0] & MlrCommunicator.HANDLE_MASK) >> 4) | MlrCommunicator.MLR_FLAG_MASK;
            final MlrCommunicator mlr = mlrCommunicators.get(handle);
            if (mlr != null) {
                mlr.onPacketReceived(value);
                return;
            }
            // Gadgetbridge #5476: non-MLR handles can also have the top bit set, so fall through.
        }

        final ByteBuffer message = ByteBuffer.wrap(value).order(ByteOrder.LITTLE_ENDIAN);
        final int handle = message.get() & 0xff;
        if (handle == 0) {
            processHandleManagement(message);
            return;
        }
        if (gfdiHandle != null && handle == gfdiHandle) {
            onGfdiBytes(Arrays.copyOfRange(value, 1, value.length));
        } else {
            PLog.d(TAG, "Message on unknown handle " + handle + ": " + PLog.hex(value));
        }
    }

    private void onGfdiBytes(final byte[] bytes) {
        cobsCoDec.receivedBytes(bytes);
        byte[] decoded;
        while ((decoded = cobsCoDec.retrieveMessage()) != null) {
            listener.onGfdiMessage(decoded);
            // A notification can end one frame and start the next; decode what is left.
            cobsCoDec.receivedBytes(new byte[0]);
        }
    }

    private void processHandleManagement(final ByteBuffer message) {
        if (message.remaining() < 9) {
            PLog.w(TAG, "Short handle management message: " + PLog.hex(message.array()));
            return;
        }
        final int type = message.get() & 0xff;
        final long clientId = message.getLong();
        if (clientId != CLIENT_ID) {
            // Replies to other apps (Garmin Connect, Gadgetbridge) are not ours.
            PLog.d(TAG, "Ignoring handle message for client " + clientId + ": " + PLog.hex(message.array()));
            return;
        }

        switch (type) {
            case REGISTER_ML_RESP: {
                final int service = message.getShort() & 0xffff;
                final int status = message.get() & 0xff;
                if (service != SERVICE_GFDI) {
                    PLog.w(TAG, "Register reply for service " + service + ", not requested");
                    return;
                }
                if (status != 0) {
                    final String reason = registerStatusName(status);
                    PLog.e(TAG, "Watch refused to open GFDI: " + reason + " (status " + status + ")");
                    listener.onGfdiClosed(reason);
                    return;
                }
                final int handle = message.get() & 0xff;
                // Older devices (eg. Forerunner 235) omit the reliable byte - treat as plain ML.
                final int reliable = message.hasRemaining() ? (message.get() & 0xff) : 0;
                PLog.i(TAG, "GFDI registered: handle=" + handle + ", reliable=" + reliable);
                gfdiHandle = handle;
                gfdiReliable = reliable != 0;
                if (gfdiReliable) {
                    final MlrCommunicator old = mlrCommunicators.remove(handle);
                    if (old != null) {
                        old.close();
                    }
                    mlrCommunicators.put(handle, new MlrCommunicator(
                            handle,
                            maxWriteSize,
                            writer::write,
                            this::onGfdiBytes
                    ));
                }
                listener.onGfdiOpen(describe());
                break;
            }
            case CLOSE_HANDLE_RESP: {
                final int service = message.getShort() & 0xffff;
                final int handle = message.get() & 0xff;
                final int status = message.get() & 0xff;
                PLog.i(TAG, "Close handle reply: service=" + service + ", handle=" + handle + ", status=" + status);
                final MlrCommunicator mlr = mlrCommunicators.remove(handle);
                if (mlr != null) {
                    mlr.close();
                }
                if (service == SERVICE_GFDI && !closingAll) {
                    // The watch closed GFDI; open it again, as Gadgetbridge does.
                    PLog.w(TAG, "GFDI handle was closed unexpectedly, registering again");
                    gfdiHandle = null;
                    writer.write("open GFDI", registerService(SERVICE_GFDI, requestReliable));
                }
                break;
            }
            case CLOSE_ALL_RESP:
                PLog.i(TAG, "Close all reply received, registering GFDI");
                closingAll = false;
                for (final MlrCommunicator mlr : mlrCommunicators.values()) {
                    mlr.close();
                }
                mlrCommunicators.clear();
                gfdiHandle = null;
                writer.write("open GFDI", registerService(SERVICE_GFDI, requestReliable));
                break;
            default:
                PLog.d(TAG, "Handle management message type " + type + ": " + PLog.hex(message.array()));
                break;
        }
    }

    @Override
    public void closeAll() {
        closingAll = true;
        for (final MlrCommunicator mlr : mlrCommunicators.values()) {
            mlr.close();
        }
        mlrCommunicators.clear();
        gfdiHandle = null;
        writer.write("close all", closeAllServices());
    }

    @Override
    public void onDisconnected() {
        for (final MlrCommunicator mlr : mlrCommunicators.values()) {
            mlr.onDisconnected();
        }
        mlrCommunicators.clear();
        gfdiHandle = null;
    }

    @NonNull
    @Override
    public String describe() {
        return "protocol v2 (multi-link), handle " + gfdiHandle + ", reliable layer " + (gfdiReliable ? "on" : "off");
    }

    public boolean isReliable() {
        return gfdiReliable;
    }

    @Nullable
    public Integer getGfdiHandle() {
        return gfdiHandle;
    }

    /**
     * Register reply status, from Gadgetbridge's protocol documentation. ALREADY_IN_USE means
     * another app (in practice Gadgetbridge) holds the watch's GFDI service.
     */
    @NonNull
    static String registerStatusName(final int status) {
        switch (status) {
            case 1: return REFUSED_INVALID_SERVICE;
            case 2: return REFUSED_PENDING_AUTH;
            case 3: return REFUSED_IN_USE;
            case 4: return REFUSED_REJECTED;
            default: return "status " + status;
        }
    }

    public static final String REFUSED_INVALID_SERVICE = "INVALID_SERVICE_ID";
    public static final String REFUSED_PENDING_AUTH = "PENDING_AUTH";
    public static final String REFUSED_IN_USE = "ALREADY_IN_USE";
    public static final String REFUSED_REJECTED = "REJECTED";

    static byte[] closeAllServices() {
        final ByteBuffer toSend = ByteBuffer.allocate(13).order(ByteOrder.LITTLE_ENDIAN);
        toSend.put((byte) 0); // handle
        toSend.put((byte) CLOSE_ALL_REQ);
        toSend.putLong(CLIENT_ID);
        toSend.putShort((short) 0);
        return toSend.array();
    }

    static byte[] registerService(final short service, final boolean reliable) {
        final ByteBuffer toSend = ByteBuffer.allocate(13).order(ByteOrder.LITTLE_ENDIAN);
        toSend.put((byte) 0);
        toSend.put((byte) REGISTER_ML_REQ);
        toSend.putLong(CLIENT_ID);
        toSend.putShort(service);
        toSend.put((byte) (reliable ? 2 : 0));
        return toSend.array();
    }

    static byte[] closeService(final short service, final int handle) {
        final ByteBuffer toSend = ByteBuffer.allocate(13).order(ByteOrder.LITTLE_ENDIAN);
        toSend.put((byte) 0);
        toSend.put((byte) CLOSE_HANDLE_REQ);
        toSend.putLong(CLIENT_ID);
        toSend.putShort(service);
        toSend.put((byte) handle);
        return toSend.array();
    }
}
