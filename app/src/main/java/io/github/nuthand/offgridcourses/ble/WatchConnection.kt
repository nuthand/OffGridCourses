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
package io.github.nuthand.offgridcourses.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import io.github.nuthand.offgridcourses.log.TransferLog
import io.github.nuthand.offgridcourses.protocol.FileUpload
import io.github.nuthand.offgridcourses.protocol.GarminCapability
import io.github.nuthand.offgridcourses.protocol.GfdiLink
import io.github.nuthand.offgridcourses.protocol.GfdiLinkV1
import io.github.nuthand.offgridcourses.protocol.MultiLinkV2
import io.github.nuthand.offgridcourses.protocol.PLog
import io.github.nuthand.offgridcourses.protocol.WatchSession
import java.util.SortedSet
import java.util.UUID

/**
 * One Bluetooth connection to an already paired Garmin watch: connects, finds Garmin's GATT
 * service, enables notifications and runs the protocol. All GATT operations go through one queue
 * on a dedicated thread, because Android allows only one outstanding operation at a time.
 *
 * The app never scans or pairs; it uses the bond Garmin Connect already made.
 */
@SuppressLint("MissingPermission") // BLUETOOTH_CONNECT is checked before a connection is created.
class WatchConnection(
    context: Context,
    private val device: BluetoothDevice,
    private val hostName: String,
    private val listener: Listener,
) {
    /** WAITING: the watch's data channel is taken, usually by Garmin Connect while it syncs; trying again. */
    enum class Phase { CONNECTING, WAITING, HANDSHAKE, READY, DISCONNECTED, FAILED }

    interface Listener {
        /** [detail] is one of the FAIL_ codes or a refusal reason from [MultiLinkV2], for FAILED. */
        fun onPhase(phase: Phase, detail: String?)
        fun onLink(description: String, mtu: Int)
        fun onDeviceInfo(info: WatchSession.DeviceInfo)
        fun onCapabilities(capabilities: Set<GarminCapability>)
        fun onFileTypes(types: List<WatchSession.FileTypeEntry>)
        fun onUploadProgress(sentBytes: Int, totalBytes: Int)

        /** [error] is null on success, otherwise the watch's reason or one of the FAIL_ codes. */
        fun onUploadFinished(success: Boolean, error: String?)
    }

    private val appContext = context.applicationContext
    private val thread = HandlerThread("watch-ble").apply { start() }
    private val handler = Handler(thread.looper)

    private var gatt: BluetoothGatt? = null
    private var receiveChar: BluetoothGattCharacteristic? = null
    private var sendChar: BluetoothGattCharacteristic? = null
    private var link: GfdiLink? = null
    private var session: WatchSession? = null
    private var mtu = 23
    private var phase: Phase = Phase.CONNECTING
    private var closing = false

    /** When the watch first said its data channel is in use, or 0. */
    private var waitingSince = 0L

    // ---- operation queue ----

    private sealed class Op(val name: String) {
        class RequestMtu(val size: Int) : Op("request MTU $size")
        class EnableNotifications(val characteristic: BluetoothGattCharacteristic) : Op("enable notifications")
        class Write(val characteristic: BluetoothGattCharacteristic, val data: ByteArray, task: String) : Op(task) {
            var attempts = 0
        }
        class Run(name: String, val block: () -> Unit) : Op(name)
    }

    private val queue = ArrayDeque<Op>()
    private var current: Op? = null
    private val opTimeout = Runnable {
        val op = current
        TransferLog.w(TAG, "Timed out waiting for ${op?.name}")
        current = null
        nextOp()
    }

    private fun enqueue(op: Op) {
        queue.addLast(op)
        if (current == null) nextOp()
    }

    private fun completeOp() {
        handler.removeCallbacks(opTimeout)
        current = null
        nextOp()
    }

    private fun nextOp() {
        if (current != null) return
        val g = gatt ?: run { queue.clear(); return }
        val op = queue.removeFirstOrNull() ?: return
        current = op
        val started = when (op) {
            is Op.RequestMtu -> g.requestMtu(op.size)
            is Op.EnableNotifications -> enableNotifications(g, op.characteristic)
            is Op.Write -> {
                op.attempts++
                writeCharacteristic(g, op.characteristic, op.data)
            }
            is Op.Run -> {
                op.block()
                current = null
                nextOp()
                return
            }
        }
        if (started) {
            handler.postDelayed(opTimeout, OP_TIMEOUT_MS)
        } else if (op is Op.Write && op.attempts < 4) {
            // The stack can be briefly busy, for example while Garmin Connect is writing too.
            current = null
            queue.addFirst(op)
            handler.postDelayed({ nextOp() }, 50L * op.attempts)
        } else {
            TransferLog.w(TAG, "Could not start ${op.name}")
            current = null
            nextOp()
        }
    }

    @Suppress("DEPRECATION")
    private fun writeCharacteristic(g: BluetoothGatt, c: BluetoothGattCharacteristic, data: ByteArray): Boolean {
        return if (Build.VERSION.SDK_INT >= 33) {
            g.writeCharacteristic(c, data, c.writeType) == BluetoothStatusCodes.SUCCESS
        } else {
            c.value = data
            g.writeCharacteristic(c)
        }
    }

    @Suppress("DEPRECATION")
    private fun enableNotifications(g: BluetoothGatt, c: BluetoothGattCharacteristic): Boolean {
        if (!g.setCharacteristicNotification(c, true)) return false
        val descriptor = c.getDescriptor(CCCD) ?: return false
        val value = if ((c.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) {
            BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        } else {
            BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
        }
        return if (Build.VERSION.SDK_INT >= 33) {
            g.writeDescriptor(descriptor, value) == BluetoothStatusCodes.SUCCESS
        } else {
            descriptor.value = value
            g.writeDescriptor(descriptor)
        }
    }

    // ---- lifecycle ----

    fun connect() {
        handler.post {
            TransferLog.i(TAG, "Connecting")
            TransferLog.d(TAG, "Watch address ${device.address}")
            setPhase(Phase.CONNECTING, null)
            gatt = device.connectGatt(appContext, false, callback, BluetoothDevice.TRANSPORT_LE)
            handler.postDelayed(handshakeTimeout, HANDSHAKE_TIMEOUT_MS)
        }
    }

    /** Releases this app's channels on the watch, then disconnects. Garmin Connect is unaffected. */
    fun disconnect() {
        handler.post {
            if (closing) return@post
            closing = true
            handler.removeCallbacks(handshakeTimeout)
            val g = gatt
            if (g == null) {
                finish(Phase.DISCONNECTED, null)
                return@post
            }
            TransferLog.i(TAG, "Disconnecting")
            link?.closeAll()
            enqueue(Op.Run("disconnect") { g.disconnect() })
            // In case the watch does not confirm the last write.
            handler.postDelayed({ gatt?.disconnect() }, 1500)
            handler.postDelayed({ if (gatt != null) finish(Phase.DISCONNECTED, null) }, 4000)
        }
    }

    private val handshakeTimeout = Runnable {
        if (phase != Phase.READY) {
            TransferLog.w(TAG, "No complete handshake after ${HANDSHAKE_TIMEOUT_MS / 1000} s")
            failAndDisconnect(FAIL_NO_ANSWER)
        }
    }

    /** Asks for the data channel again, after the watch said another app is using it. */
    private val retryLink = Runnable { askAgain() }

    private fun askAgain() {
        if (closing) return
        // No answer at all to this counts as a failure, or the app would wait for ever.
        handler.removeCallbacks(handshakeTimeout)
        handler.postDelayed(handshakeTimeout, HANDSHAKE_TIMEOUT_MS)
        enqueue(Op.Run("retry link") { link?.start() })
    }

    private fun failAndDisconnect(reason: String) {
        if (closing) return
        closing = true
        handler.removeCallbacks(handshakeTimeout)
        setPhase(Phase.FAILED, reason)
        val g = gatt
        if (g == null) {
            finish(Phase.FAILED, reason)
        } else {
            g.disconnect()
            handler.postDelayed({ if (gatt != null) finish(Phase.FAILED, reason) }, 3000)
        }
    }

    private fun finish(finalPhase: Phase, detail: String?) {
        handler.removeCallbacksAndMessages(null)
        session?.abortUpload(FAIL_LOST)
        link?.onDisconnected()
        link = null
        session = null
        queue.clear()
        current = null
        gatt?.close()
        gatt = null
        if (phase != Phase.FAILED) setPhase(finalPhase, detail)
        thread.quitSafely()
    }

    private fun setPhase(newPhase: Phase, detail: String?) {
        phase = newPhase
        listener.onPhase(newPhase, detail)
    }

    // ---- GATT callbacks, moved onto our thread ----

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            handler.post { onConnectionState(g, status, newState) }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            handler.post { onServices(g, status) }
        }

        override fun onMtuChanged(g: BluetoothGatt, newMtu: Int, status: Int) {
            handler.post {
                TransferLog.i(TAG, "MTU $newMtu, status $status")
                if (status == BluetoothGatt.GATT_SUCCESS && newMtu >= 23) {
                    mtu = newMtu
                    link?.setMaxWriteSize(minOf(512, newMtu - 3))
                }
                if (current is Op.RequestMtu) completeOp()
            }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            handler.post {
                if (status != BluetoothGatt.GATT_SUCCESS) TransferLog.w(TAG, "Enabling notifications failed, status $status")
                if (current is Op.EnableNotifications) completeOp()
            }
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            handler.post {
                if (status != BluetoothGatt.GATT_SUCCESS) TransferLog.w(TAG, "Write ${current?.name} failed, status $status")
                if (current is Op.Write) completeOp()
            }
        }

        // Android 13 and newer.
        override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
            val copy = value.copyOf()
            handler.post { onNotification(characteristic, copy) }
        }

        // Android 12 and older.
        @Deprecated("Deprecated in Android 13")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT >= 33) return
            val copy = characteristic.value?.copyOf() ?: return
            handler.post { onNotification(characteristic, copy) }
        }
    }

    private fun onConnectionState(g: BluetoothGatt, status: Int, newState: Int) {
        TransferLog.i(TAG, "Connection state $newState, status $status")
        if (newState == BluetoothProfile.STATE_CONNECTED) {
            if (closing) {
                g.disconnect()
                return
            }
            if (!g.discoverServices()) failAndDisconnect(FAIL_SERVICES)
        } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
            if (closing || phase == Phase.READY) {
                finish(Phase.DISCONNECTED, null)
            } else {
                TransferLog.w(TAG, "Connection lost before the handshake finished, status $status")
                setPhase(Phase.FAILED, FAIL_LOST)
                finish(Phase.FAILED, null)
            }
        }
    }

    private fun findCharacteristic(g: BluetoothGatt, uuid: UUID): BluetoothGattCharacteristic? =
        g.services.firstNotNullOfOrNull { it.getCharacteristic(uuid) }

    private fun onServices(g: BluetoothGatt, status: Int) {
        if (status != BluetoothGatt.GATT_SUCCESS) {
            TransferLog.w(TAG, "Service discovery failed, status $status")
            failAndDisconnect(FAIL_SERVICES)
            return
        }
        val linkListener = object : GfdiLink.Listener {
            override fun onGfdiOpen(description: String) {
                TransferLog.i(TAG, "GFDI open: $description")
                // The handshake gets its full time from here, also after waiting for the channel.
                handler.removeCallbacks(handshakeTimeout)
                handler.postDelayed(handshakeTimeout, HANDSHAKE_TIMEOUT_MS)
                setPhase(Phase.HANDSHAKE, null)
                listener.onLink(description, mtu)
            }

            override fun onGfdiMessage(message: ByteArray) {
                session?.onMessage(message)
            }

            override fun onGfdiClosed(reason: String) {
                // Garmin Connect holds the channel while it talks to the watch, for example while
                // syncing. Keep the connection and ask again until it is done, for a while.
                if (reason == MultiLinkV2.REFUSED_IN_USE && !closing) {
                    val now = SystemClock.elapsedRealtime()
                    if (waitingSince == 0L) waitingSince = now
                    if (now - waitingSince < IN_USE_WAIT_MS) {
                        TransferLog.i(TAG, "Data channel in use, probably by Garmin Connect; asking again in ${IN_USE_RETRY_MS / 1000} s")
                        handler.removeCallbacks(handshakeTimeout)
                        setPhase(Phase.WAITING, null)
                        handler.postDelayed(retryLink, IN_USE_RETRY_MS)
                        return
                    }
                    TransferLog.w(TAG, "Data channel still in use after ${IN_USE_WAIT_MS / 1000} s")
                }
                failAndDisconnect(reason)
            }
        }
        // Writes come from our thread, and from the main thread when the reliable layer retransmits.
        // On our thread they are queued at once, so they keep their order relative to other ops.
        val gattWriter = GfdiLink.GattWriter { task, data ->
            val queueWrite = {
                sendChar?.let { c ->
                    PLog.d(TAG, "write $task: ${PLog.hex(data)}")
                    enqueue(Op.Write(c, data, task))
                }
            }
            if (Looper.myLooper() == thread.looper) queueWrite() else handler.post { queueWrite() }
        }

        // Protocol v2: a pair of multi-link characteristics, send = receive + 0x10 (2810/2820).
        var newLink: GfdiLink? = null
        for (i in ML_RECEIVE.indices) {
            val rx = findCharacteristic(g, ML_RECEIVE[i])
            val tx = findCharacteristic(g, ML_SEND[i])
            if (rx != null && tx != null) {
                receiveChar = rx
                sendChar = tx
                newLink = MultiLinkV2(gattWriter, linkListener, true)
                TransferLog.i(TAG, "Using multi-link ${rx.uuid} / ${tx.uuid}")
                break
            }
        }
        // Some watches (eg. Forerunner 235) have one characteristic that is writable and notifiable.
        if (newLink == null) {
            for (uuid in ML_RECEIVE) {
                val c = findCharacteristic(g, uuid) ?: continue
                val p = c.properties
                val writable = (p and (BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) != 0
                val notifiable = (p and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0
                if (writable && notifiable) {
                    receiveChar = c
                    sendChar = c
                    newLink = MultiLinkV2(gattWriter, linkListener, true)
                    TransferLog.i(TAG, "Using single multi-link characteristic $uuid")
                    break
                }
            }
        }
        // Protocol v1: dedicated GFDI characteristics on older watches.
        if (newLink == null) {
            for ((send, receive) in V1_PAIRS) {
                val tx = findCharacteristic(g, send)
                val rx = findCharacteristic(g, receive)
                if (tx != null && rx != null) {
                    receiveChar = rx
                    sendChar = tx
                    newLink = GfdiLinkV1(gattWriter, linkListener)
                    TransferLog.i(TAG, "Using protocol v1 ${rx.uuid} / ${tx.uuid}")
                    break
                }
            }
        }
        if (newLink == null) {
            TransferLog.w(TAG, "No Garmin service found. Services: ${g.services.joinToString { it.uuid.toString() }}")
            failAndDisconnect(FAIL_NOT_GARMIN)
            return
        }

        link = newLink
        session = WatchSession(newLink, object : WatchSession.Listener {
            override fun onDeviceInfo(info: WatchSession.DeviceInfo) = listener.onDeviceInfo(info)

            override fun onCapabilities(capabilities: SortedSet<GarminCapability>) {
                handler.removeCallbacks(handshakeTimeout)
                listener.onCapabilities(capabilities)
                setPhase(Phase.READY, null)
            }

            override fun onSupportedFileTypes(fileTypes: List<WatchSession.FileTypeEntry>) = listener.onFileTypes(fileTypes)
        }, hostName, Build.MANUFACTURER ?: "", Build.DEVICE ?: "")

        val rx = receiveChar!!
        enqueue(Op.RequestMtu(515))
        enqueue(Op.EnableNotifications(rx))
        enqueue(Op.Run("start link") { link?.start() })
    }

    private fun onNotification(characteristic: BluetoothGattCharacteristic, value: ByteArray) {
        if (characteristic.uuid != receiveChar?.uuid) return
        PLog.d(TAG, "notify: ${PLog.hex(value)}")
        link?.onNotification(value)
    }

    // ---- uploads ----

    private val uploadWatchdog = Runnable {
        TransferLog.w(TAG, "No answer from the watch during the upload")
        session?.abortUpload(FAIL_NO_ANSWER)
    }

    /**
     * Sends one FIT file to the watch: a course (sub type 6) or locations (sub type 8). Progress
     * and the result arrive through the listener. Only works once the handshake is complete.
     */
    fun sendFile(file: ByteArray, subType: Int) {
        handler.post {
            val s = session
            if (s == null || phase != Phase.READY) {
                listener.onUploadFinished(false, FAIL_NOT_READY)
                return@post
            }
            val started = s.startUpload(file, FIT_DATA_TYPE, subType, object : FileUpload.Listener {
                override fun onProgress(sentBytes: Int, totalBytes: Int) {
                    handler.removeCallbacks(uploadWatchdog)
                    handler.postDelayed(uploadWatchdog, UPLOAD_STEP_TIMEOUT_MS)
                    listener.onUploadProgress(sentBytes, totalBytes)
                }

                override fun onFinished(success: Boolean, error: String?) {
                    handler.removeCallbacks(uploadWatchdog)
                    listener.onUploadFinished(success, error)
                }
            })
            if (started) {
                handler.postDelayed(uploadWatchdog, UPLOAD_STEP_TIMEOUT_MS)
            } else {
                listener.onUploadFinished(false, FAIL_BUSY)
            }
        }
    }

    companion object {
        private const val TAG = "Ble"
        private const val OP_TIMEOUT_MS = 5000L
        private const val HANDSHAKE_TIMEOUT_MS = 25_000L
        private const val IN_USE_RETRY_MS = 2_000L
        private const val IN_USE_WAIT_MS = 60_000L
        private const val UPLOAD_STEP_TIMEOUT_MS = 15_000L

        const val FIT_DATA_TYPE = 128
        const val FIT_SUBTYPE_COURSE = 6
        const val FIT_SUBTYPE_LOCATION = 8

        // Failure codes, mapped to texts by the screen.
        const val FAIL_NO_ANSWER = "no_answer"
        const val FAIL_SERVICES = "services"
        const val FAIL_LOST = "lost"
        const val FAIL_NOT_GARMIN = "not_garmin"
        const val FAIL_NOT_READY = "not_ready"
        const val FAIL_BUSY = "busy"

        /** Stopped by the user, or by leaving the app. */
        const val FAIL_STOPPED = "stopped"
        /** The course or waypoints could not be made into a file. */
        const val FAIL_CONVERT = "convert"

        private val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        /** Garmin multi-link service, 6A4E2800-667B-11E3-949A-0800200C9A66. */
        val ML_SERVICE: UUID = UUID.fromString("6a4e2800-667b-11e3-949a-0800200c9a66")

        private val ML_RECEIVE = listOf("2810", "2811", "2812", "2813", "2814").map { UUID.fromString("6a4e$it-667b-11e3-949a-0800200c9a66") }
        private val ML_SEND = listOf("2820", "2821", "2822", "2823", "2824").map { UUID.fromString("6a4e$it-667b-11e3-949a-0800200c9a66") }

        /** Protocol v1 [send, receive] pairs: vivomove HR style, then vivofit / Forerunner 620 style. */
        private val V1_PAIRS = listOf(
            UUID.fromString("6a4e4c80-667b-11e3-949a-0800200c9a66") to UUID.fromString("6a4ecd28-667b-11e3-949a-0800200c9a66"),
            UUID.fromString("df334c80-e6a7-d082-274d-78fc66f85e16") to UUID.fromString("4acbcd28-7425-868e-f447-915c8f00d0cb"),
        )

        /** Service UUIDs that mark a bonded device as a Garmin, if Android has them cached. */
        val GARMIN_SERVICES: Set<UUID> = setOf(
            ML_SERVICE,
            UUID.fromString("6a4e2401-667b-11e3-949a-0800200c9a66"),
            UUID.fromString("9b012401-bc30-ce9a-e111-0f67e491abde"),
        )
    }
}
