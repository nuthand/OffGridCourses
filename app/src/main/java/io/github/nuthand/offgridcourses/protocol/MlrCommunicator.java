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

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.Nullable;

import java.util.Arrays;
import java.util.LinkedList;

/**
 * As per <a href="https://gadgetbridge.org/internals/specifics/garmin-protocol/#multi-link-reliable-protocol">the docs.</a>
 */
public class MlrCommunicator {
    private final String tag;

    public static final int MLR_FLAG_MASK = 0x80;
    public static final int HANDLE_MASK = 0x70;
    public static final int HANDLE_SHIFT = 4;
    public static final int REQ_NUM_MASK = 0x0F;
    public static final int SEQ_NUM_MASK = 0x3F;

    private static final int MAX_SEQ_NUM = 0x3F;
    private static final int INITIAL_MAX_UNACKED_SEND = 0x20;
    private static final int MAX_RETRANSMISSION_TIMEOUT = 20000;
    private static final int INITIAL_RETRANSMISSION_TIMEOUT = 1000;
    private static final int ACK_TIMEOUT = 20;
    private static final int ACK_TRIGGER_THRESHOLD = 5;

    private final int handle;

    private final Object lock = new Object();

    private int maxPacketSize;

    private int lastSendAck = 0x00;
    private int nextSendSeq = 0x00;
    private int nextRcvSeq = 0x00;
    private int lastRcvAck = 0x00;
    private int maxNumUnackedSend = INITIAL_MAX_UNACKED_SEND;
    private int retransmissionTimeout = INITIAL_RETRANSMISSION_TIMEOUT;

    private final LinkedList<Fragment> fragmentQueue = new LinkedList<>();
    private final Fragment[] sentFragments = new Fragment[MAX_SEQ_NUM + 1];

    private final Handler timeoutHandler = new Handler(Looper.getMainLooper());
    private final Runnable ackRunnable = this::onAckTimeout;
    private final Runnable retransmissionRunnable = this::onRetransmissionTimeout;

    private volatile boolean closed = false;

    private final MessageSender messageSender;
    private final MessageReceiver messageReceiver;

    @Nullable
    private AckListener ackListener;

    public MlrCommunicator(final int handle,
                           final int maxPacketSize,
                           final MessageSender messageSender,
                           final MessageReceiver messageReceiver) {
        this.tag = "Mlr(" + handle + ")";
        this.handle = handle;
        this.maxPacketSize = maxPacketSize;
        this.messageSender = messageSender;
        this.messageReceiver = messageReceiver;
    }

    public void setMaxPacketSize(final int maxPacketSize) {
        synchronized (lock) {
            this.maxPacketSize = maxPacketSize;
        }
    }

    public void setAckListener(@Nullable final AckListener listener) {
        synchronized (lock) {
            this.ackListener = listener;
        }
    }

    public void sendMessage(final String taskName, final byte[] message) {
        if (message == null || message.length == 0) {
            return;
        }

        logD(
                "Queuing MLR message for '{}' ({} bytes)",
                taskName,
                message.length
        );

        synchronized (lock) {
            int remainingBytes = message.length;
            int i = 0;
            if (remainingBytes > maxPacketSize - 2) {
                int position = 0;
                while (remainingBytes > 0) {
                    final byte[] fragment = Arrays.copyOfRange(message, position, position + Math.min(remainingBytes, maxPacketSize - 2));
                    fragmentQueue.add(new Fragment(taskName, i++, fragment, 0));
                    position += fragment.length;
                    remainingBytes -= fragment.length;
                }
            } else {
                fragmentQueue.add(new Fragment(taskName, 0, message, 0));
            }

            runProtocolLocked();
        }
    }

    public void onPacketReceived(final byte[] packet) {
        if (packet.length < 2) {
            logW("MLR packet too short: {}", packet.length);
            return;
        }

        // MLR header
        final int byte0 = packet[0] & 0xFF;
        final int byte1 = packet[1] & 0xFF;

        if ((byte0 & MLR_FLAG_MASK) == 0) {
            logE("Received non-MLR packet");
            return;
        }

        final int packetHandle = (byte0 & HANDLE_MASK) >> HANDLE_SHIFT;
        final int reqNum = ((byte0 & REQ_NUM_MASK) << 2) | ((byte1 >> 6) & 0x03);
        final int seqNum = byte1 & SEQ_NUM_MASK;

        if (packetHandle != (handle & 0x07)) {
            logE("MLR packet for wrong handle: expected {}, got {}", handle & 0x07, packetHandle);
            return;
        }

        logD(
                "MLR packet received: reqNum={}, seqNum={}, dataLen={}",
                reqNum,
                seqNum,
                packet.length - 2
        );

        final byte[] data;
        synchronized (lock) {
            data = processPacketLocked(reqNum, seqNum, packet);
        }

        if (data != null) {
            try {
                messageReceiver.onDataReceived(data);
            } catch (final Exception e) {
                logE("Receiver failed to handle MLR data", e);
            }
        }

        synchronized (lock) {
            if (data != null) {
                scheduleAckIfNeededLocked();
            }
            runProtocolLocked();
        }
    }

    /**
     * Updates the ACK and sequence state for a received packet. Returns the payload when the
     * packet is in sequence, or null.
     */
    @Nullable
    private byte[] processPacketLocked(final int reqNum, final int seqNum, final byte[] packet) {
        // Process ACK if request number changed
        if (reqNum != lastRcvAck) {
            processAckLocked(reqNum);
        }

        if (packet.length <= 2) {
            return null;
        }

        if (seqNum != nextRcvSeq) {
            logW("Out-of-sequence packet - expected {}, got {}", nextRcvSeq, seqNum);
            // Correct sequence will be retransmitted by sender
            // Regardless, re-send the expected ack since the sender shouldn't be sending these
            sendAckPacketLocked();
            return null;
        }

        nextRcvSeq = (nextRcvSeq + 1) % (MAX_SEQ_NUM + 1);
        return Arrays.copyOfRange(packet, 2, packet.length);
    }

    private void processAckLocked(final int reqNum) {
        final int numAcked = (reqNum - lastRcvAck + MAX_SEQ_NUM + 1) % (MAX_SEQ_NUM + 1);
        final int numUnacked = (nextSendSeq - lastRcvAck + MAX_SEQ_NUM + 1) % (MAX_SEQ_NUM + 1);

        logD(
                "Processing ACK: reqNum={}, numAcked={}, numUnacked={}, will expire fragments [{}, {}]",
                reqNum,
                numAcked,
                numUnacked,
                lastRcvAck,
                reqNum - 1
        );

        // Stop retransmission timer
        timeoutHandler.removeCallbacks(retransmissionRunnable);

        // Remove acked messages from the array
        int ackedBytes = 0;
        for (int i = lastRcvAck; i != reqNum; i = (i + 1) % (MAX_SEQ_NUM + 1)) {
            if (sentFragments[i] == null) {
                logE("Attempting to expire null fragment at index {}", i);
            } else {
                ackedBytes += sentFragments[i].data().length;
            }
            sentFragments[i] = null;
        }

        lastRcvAck = reqNum;

        // Recover from a retransmission backoff
        retransmissionTimeout = INITIAL_RETRANSMISSION_TIMEOUT;
        maxNumUnackedSend = Math.min(maxNumUnackedSend + numAcked, INITIAL_MAX_UNACKED_SEND);

        if (ackListener != null && ackedBytes > 0) {
            ackListener.onAcked(ackedBytes, fragmentQueue.isEmpty() && lastRcvAck == nextSendSeq);
        }

        // Restart retransmission timer if there are still unacked packets
        if (lastRcvAck != nextSendSeq) {
            startRetransmissionTimerLocked();
        }
    }

    private void scheduleAckIfNeededLocked() {
        timeoutHandler.removeCallbacks(ackRunnable);

        final int numRcvdUnacked = (nextRcvSeq - lastSendAck + MAX_SEQ_NUM + 1) % (MAX_SEQ_NUM + 1);
        if (numRcvdUnacked >= ACK_TRIGGER_THRESHOLD) {
            sendAckPacketLocked();
        } else {
            timeoutHandler.postDelayed(ackRunnable, ACK_TIMEOUT);
            logD("Started ack timer: {}ms", ACK_TIMEOUT);
        }
    }

    private void onAckTimeout() {
        synchronized (lock) {
            sendAckPacketLocked();
        }
    }

    private void sendAckPacketLocked() {
        if (closed) {
            logW("Attempted to send ack packet after closed");
            return;
        }

        timeoutHandler.removeCallbacks(ackRunnable);

        // Send ACK-only packet (no data)
        byte[] packet = createPacket(nextRcvSeq, 0, new byte[0]);
        messageSender.sendPacket("ack reqNum=" + nextRcvSeq, packet);
        lastSendAck = nextRcvSeq;
        logD("Sent ACK packet: reqNum={}", nextRcvSeq);
    }

    private void runProtocolLocked() {
        if (closed) {
            logW("Attempted to run protocol after closed");
            return;
        }

        Fragment fragment;
        while ((fragment = fragmentQueue.peek()) != null) {
            final int numSentUnacked = (nextSendSeq - lastRcvAck + MAX_SEQ_NUM + 1) % (MAX_SEQ_NUM + 1);
            if (numSentUnacked >= maxNumUnackedSend) {
                logD("Cannot send more packets: {} unacked, max {}", numSentUnacked, maxNumUnackedSend);
                return;
            }
            fragmentQueue.poll();

            // Update the fragment with the current reqNum before storing it
            final Fragment fragmentWithReqNum = new Fragment(fragment.taskName, fragment.num, fragment.data, nextRcvSeq);
            final byte[] packet = createPacket(nextRcvSeq, nextSendSeq, fragment.data);
            messageSender.sendPacket(fragment.taskName + " (" + fragment.num + ")", packet);
            sentFragments[nextSendSeq] = fragmentWithReqNum;

            nextSendSeq = (nextSendSeq + 1) % (MAX_SEQ_NUM + 1);

            // Start retransmission timer if this is the first unacked packet
            if (numSentUnacked == 0) {
                startRetransmissionTimerLocked();
            }

            logD("Sent MLR packet: seqNum={}, dataLen={}", (nextSendSeq - 1 + MAX_SEQ_NUM + 1) % (MAX_SEQ_NUM + 1), fragment.data.length);
        }
    }

    private byte[] createPacket(final int reqNum, final int seqNum, final byte[] data) {
        byte[] packet = new byte[2 + data.length];

        // First byte: MLR flag (1) + handle (3 bits) + reqNum high bits (4 bits)
        packet[0] = (byte) (MLR_FLAG_MASK | ((handle & 0x07) << HANDLE_SHIFT) | ((reqNum >> 2) & REQ_NUM_MASK));

        // Second byte: reqNum low bits (2 bits) + seqNum (6 bits)
        packet[1] = (byte) (((reqNum & 0x03) << 6) | (seqNum & SEQ_NUM_MASK));

        // Data
        System.arraycopy(data, 0, packet, 2, data.length);

        return packet;
    }

    private void startRetransmissionTimerLocked() {
        timeoutHandler.removeCallbacks(retransmissionRunnable);
        timeoutHandler.postDelayed(retransmissionRunnable, retransmissionTimeout);

        logD("Started retransmission timer: {}ms", retransmissionTimeout);
    }

    private void onRetransmissionTimeout() {
        synchronized (lock) {
            if (closed) {
                logW("Attempted to retransmission timeout after closed");
                return;
            }

            logD("Retransmission timeout expired");

            // Backoff retransmission timeout and reduce the maximum unacked
            retransmissionTimeout = Math.min(retransmissionTimeout * 2, MAX_RETRANSMISSION_TIMEOUT);
            maxNumUnackedSend = Math.max(1, maxNumUnackedSend / 2);

            logD(
                    "Retransmission: timeout={}ms, maxUnacked={}, will re-send fragments [{}, {}]",
                    retransmissionTimeout,
                    maxNumUnackedSend,
                    lastRcvAck,
                    nextSendSeq - 1
            );

            for (int i = lastRcvAck; i != nextSendSeq; i = (i + 1) % (MAX_SEQ_NUM + 1)) {
                logD("Re-sending fragment {}", i);
                final Fragment fragment = sentFragments[i];
                if (fragment == null) {
                    logE("Attempting to re-send null fragment at index {}", i);
                    continue;
                }
                // Use the original reqNum that was stored when the fragment was first sent
                final byte[] packet = createPacket(fragment.reqNum, i, fragment.data);
                messageSender.sendPacket("retransmission " + fragment.taskName + " (" + fragment.num + ")", packet);
            }

            startRetransmissionTimerLocked();
        }
    }

    public void close() {
        logD("Closing MLR communicator");

        synchronized (lock) {
            closed = true;

            timeoutHandler.removeCallbacksAndMessages(null);

            fragmentQueue.clear();
        }
    }

    public void onDisconnected() {
        synchronized (lock) {
            closed = true;
            timeoutHandler.removeCallbacksAndMessages(null);
        }
    }

    private void logD(final String format, final Object... args) {
        PLog.d(tag, fmt(format, args));
    }

    private void logI(final String format, final Object... args) {
        PLog.i(tag, fmt(format, args));
    }

    private void logW(final String format, final Object... args) {
        PLog.w(tag, fmt(format, args));
    }

    private void logE(final String format, final Object... args) {
        PLog.e(tag, fmt(format, args));
    }

    /** Fills slf4j-style {} placeholders, so the ported log lines stay as in Gadgetbridge. */
    private static String fmt(final String format, final Object... args) {
        final StringBuilder sb = new StringBuilder();
        int argIndex = 0;
        int i = 0;
        while (i < format.length()) {
            if (i + 1 < format.length() && format.charAt(i) == '{' && format.charAt(i + 1) == '}' && argIndex < args.length) {
                final Object arg = args[argIndex++];
                sb.append(arg instanceof byte[] ? PLog.hex((byte[]) arg) : String.valueOf(arg));
                i += 2;
            } else {
                sb.append(format.charAt(i++));
            }
        }
        while (argIndex < args.length) {
            final Object arg = args[argIndex++];
            if (arg instanceof Throwable) {
                sb.append(" (").append(arg).append(')');
            }
        }
        return sb.toString();
    }

    public interface MessageSender {
        void sendPacket(String taskName, byte[] packet);
    }

    public interface MessageReceiver {
        void onDataReceived(final byte[] data);
    }

    public interface AckListener {
        /**
         * Called for each acknowledgement, with the number of data bytes that it acknowledges, and whether all
         * queued data is now acknowledged.
         */
        void onAcked(int ackedBytes, boolean allAcked);
    }

    private record Fragment(String taskName, int num, byte[] data, int reqNum) {
    }
}

