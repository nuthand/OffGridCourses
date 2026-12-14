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

/**
 * Direct GFDI over a dedicated characteristic pair (protocol v1, older watches such as the
 * vivomove HR or Forerunner 620), ported from Gadgetbridge's CommunicatorV1. There is no handle
 * management: the watch starts talking once notifications are on.
 */
public final class GfdiLinkV1 implements GfdiLink {
    private static final String TAG = "GfdiV1";

    private final GattWriter writer;
    private final Listener listener;
    private final CobsCoDec cobsCoDec = new CobsCoDec();
    private int maxWriteSize = 20;

    public GfdiLinkV1(@NonNull final GattWriter writer, @NonNull final Listener listener) {
        this.writer = writer;
        this.listener = listener;
    }

    @Override
    public void start() {
        PLog.i(TAG, "Using protocol v1, waiting for the watch");
        listener.onGfdiOpen(describe());
    }

    @Override
    public void sendGfdi(@NonNull final String task, @NonNull final byte[] message) {
        final byte[] payload = CobsCoDec.encode(message);
        final int chunk = maxWriteSize - 1; // as in Gadgetbridge
        int position = 0;
        while (position < payload.length) {
            final int size = Math.min(chunk, payload.length - position);
            final byte[] packet = new byte[size];
            System.arraycopy(payload, position, packet, 0, size);
            writer.write(task, packet);
            position += size;
        }
    }

    @Override
    public void onNotification(@NonNull final byte[] value) {
        cobsCoDec.receivedBytes(value);
        byte[] decoded;
        while ((decoded = cobsCoDec.retrieveMessage()) != null) {
            listener.onGfdiMessage(decoded);
            cobsCoDec.receivedBytes(new byte[0]);
        }
    }

    @Override
    public void setMaxWriteSize(final int maxWriteSize) {
        this.maxWriteSize = maxWriteSize;
    }

    @Override
    public void closeAll() {
        // Nothing to release in protocol v1.
    }

    @Override
    public void onDisconnected() {
    }

    @NonNull
    @Override
    public String describe() {
        return "protocol v1 (direct GFDI)";
    }
}
