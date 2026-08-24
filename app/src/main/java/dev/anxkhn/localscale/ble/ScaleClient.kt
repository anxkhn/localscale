package dev.anxkhn.localscale.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import dev.anxkhn.localscale.domain.BodyComposition
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

enum class LinkPhase {
    Idle,
    Connecting,
    Discovering,
    Handshaking,
    Ready,
    Measuring,
    Done,
    Failed,
}

data class LiveSession(
    val phase: LinkPhase = LinkPhase.Idle,
    val status: String = "Idle",
    val liveWeightKg: Double? = null,
    val stableWeightKg: Double? = null,
    val adc: Int? = null,
    val algorithmId: Int? = null,
    val heartRate: Int? = null,
    val temperatureC: Double? = null,
    val composition: BodyComposition? = null,
    val error: String? = null,
)

class ScaleClient(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val adapter = context.getSystemService(BluetoothManager::class.java).adapter
    private var gatt: BluetoothGatt? = null
    private var writeA7: BluetoothGattCharacteristic? = null
    private var writeA6: BluetoothGattCharacteristic? = null
    private val assemblerA6 = FrameAssembler()
    private val assemblerA7 = FrameAssembler()
    private var handshakeKey: ByteArray? = null
    private var handshakeDone = CompletableDeferred<Boolean>()
    private var notifyJob: Job? = null

    var cid: Int = 0x000E
    var macDisplay: String = ""
    var currentUser: ScaleUserPacket? = null
    var allUsers: List<ScaleUserPacket> = emptyList()

    private val _session = MutableStateFlow(LiveSession())
    val session: StateFlow<LiveSession> = _session.asStateFlow()

    private val _events = MutableSharedFlow<ScaleEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<ScaleEvent> = _events.asSharedFlow()

    private var fatA = PartialFat()
    private var fatB = PartialFat()
    private var lastAddress: String = ""
    private var connectAttempts = 0
    private val gattQueue = ArrayDeque<() -> Unit>()
    private var gattBusy = false

    fun resetIdle() {
        update { LiveSession(phase = LinkPhase.Idle, status = "Ready") }
    }

    fun markBroadcastListening(name: String) {
        update { copy(phase = LinkPhase.Measuring, status = "Listening to $name. Stay on the scale.", error = null) }
    }

    fun applyBroadcast(reading: BroadcastReading) {
        val statusText = when (reading.status) {
            0x00 -> if (reading.stable) "Weight locked" else "Weighing…"
            0x01 -> "Reading impedance…"
            0x02 -> "Impedance ${reading.adc} Ω"
            0x03 -> "Impedance failed. Weight still saved."
            0xFF -> "Done"
            else -> "Broadcast ${reading.status}"
        }
        val phase = if (reading.status == 0xFF) LinkPhase.Done else LinkPhase.Measuring
        update {
            copy(
                phase = phase,
                status = statusText,
                liveWeightKg = if (!reading.stable) reading.weightKg else liveWeightKg,
                stableWeightKg = if (reading.stable) reading.weightKg else stableWeightKg,
                adc = reading.adc.takeIf { it in 1..1000 } ?: adc,
                algorithmId = reading.algorithmId,
                error = null,
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(address: String, displayMac: String, deviceCid: Int) {
        closeGatt()
        lastAddress = address
        connectAttempts = 0
        macDisplay = displayMac.ifBlank { address }
        cid = if (deviceCid != 0) deviceCid else 0x000E
        handshakeDone = CompletableDeferred()
        handshakeKey = null
        fatA = PartialFat()
        fatB = PartialFat()
        assemblerA6.reset()
        assemblerA7.reset()
        gattQueue.clear()
        gattBusy = false
        update { copy(phase = LinkPhase.Connecting, status = "Connecting…", error = null) }
        openGatt(address)
    }

    @SuppressLint("MissingPermission")
    private fun openGatt(address: String) {
        val device = adapter.getRemoteDevice(address)
        gatt = if (Build.VERSION.SDK_INT >= 23) {
            device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        } else {
            device.connectGatt(context, false, callback)
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        notifyJob?.cancel()
        closeGatt()
        if (_session.value.phase != LinkPhase.Done) {
            update { copy(phase = LinkPhase.Idle, status = "Disconnected") }
        }
    }

    @SuppressLint("MissingPermission")
    private fun closeGatt() {
        runCatching { gatt?.disconnect() }
        runCatching { gatt?.close() }
        gatt = null
        writeA6 = null
        writeA7 = null
        gattQueue.clear()
        gattBusy = false
    }

    @SuppressLint("MissingPermission")
    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                connectAttempts = 0
                if (Build.VERSION.SDK_INT >= 21) {
                    gatt.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)
                }
                update { copy(phase = LinkPhase.Discovering, status = "Discovering services…") }
                gatt.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                if (status == 133 && connectAttempts < 2 && lastAddress.isNotBlank()) {
                    connectAttempts++
                    closeGatt()
                    update { copy(status = "Retrying connection…") }
                    scope.launch {
                        delay(700)
                        openGatt(lastAddress)
                    }
                    return
                }
                if (_session.value.phase != LinkPhase.Done) {
                    update {
                        copy(
                            phase = LinkPhase.Failed,
                            status = "Disconnected",
                            error = "Scale dropped the link (status $status)",
                        )
                    }
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            val service = gatt.services.orEmpty().firstOrNull { svc ->
                svc.uuid.toString().contains("ffe0", ignoreCase = true)
            }
            if (service == null) {
                val ids = gatt.services.orEmpty().joinToString { it.uuid.toString().takeLast(8) }
                update { copy(phase = LinkPhase.Failed, status = "Wrong device", error = "No FFE0 service. Saw: $ids") }
                return
            }
            writeA7 = service.getCharacteristic(UUID.fromString(AilinkUuids.WRITE_A7))
            writeA6 = service.getCharacteristic(UUID.fromString(AilinkUuids.A6))
            val notifyA7 = service.getCharacteristic(UUID.fromString(AilinkUuids.NOTIFY_A7))
            val notifyA6 = service.getCharacteristic(UUID.fromString(AilinkUuids.A6))
            enqueue { enableNotify(gatt, notifyA7) }
            enqueue { enableNotify(gatt, notifyA6) }
            enqueue { startHandshake() }
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
        ) {
            finishGattOp()
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            finishGattOp()
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            handleNotify(characteristic.uuid, value)
        }

        @Deprecated("Deprecated in Java")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
        ) {
            @Suppress("DEPRECATION")
            handleNotify(characteristic.uuid, characteristic.value ?: return)
        }
    }

    private fun handleNotify(uuid: UUID, value: ByteArray) {
        val isA6 = uuid.toString().equals(AilinkUuids.A6, ignoreCase = true)
        val frames = if (isA6) assemblerA6.push(value) else assemblerA7.push(value)
        frames.forEach { frame ->
            if ((frame[0].toInt() and 0xFF) == AilinkFrames.A6_START) handleA6(frame)
            else handleA7(frame)
        }
    }

    private fun handleA6(frame: ByteArray) {
        val payload = AilinkFrames.a6Payload(frame) ?: return
        val cmd = payload.firstOrNull()?.toInt()?.and(0xFF) ?: return
        if (cmd == 0x23 || (frame.size >= 3 && (frame[2].toInt() and 0xFF) == 0x23)) {
            val reply = AilinkFrames.handshakeReply(frame)
            if (reply != null) writeA6(reply)
            return
        }
        if (cmd == 0x24 || (frame.size >= 3 && (frame[2].toInt() and 0xFF) == 0x24)) {
            val key = handshakeKey
            val ok = key != null && AilinkFrames.handshakeOk(key, frame)
            if (handshakeDone.complete(ok)) {
                if (ok) {
                    update { copy(phase = LinkPhase.Ready, status = "Connected. Step on the scale.") }
                    scope.launch { onReady() }
                    emit(ScaleEvent.HandshakeOk)
                } else {
                    update { copy(phase = LinkPhase.Failed, status = "Handshake failed", error = "Scale rejected the session") }
                    emit(ScaleEvent.HandshakeFailed)
                }
            }
            return
        }
        AilinkParser.parseA6(payload)?.let(::onEvent)
    }

    private fun handleA7(frame: ByteArray) {
        val plain = runCatching { AilinkFrames.decryptA7(frame, macDisplay) }.getOrNull() ?: return
        AilinkParser.parseA7(plain)?.let(::onEvent)
    }

    private fun onEvent(event: ScaleEvent) {
        emit(event)
        when (event) {
            is ScaleEvent.LiveWeight -> update {
                copy(phase = LinkPhase.Measuring, status = "Weighing…", liveWeightKg = event.kg)
            }
            is ScaleEvent.StableWeight -> update {
                copy(phase = LinkPhase.Measuring, status = "Measuring composition…", stableWeightKg = event.kg)
            }
            is ScaleEvent.ImpedanceMeasuring -> update { copy(status = "Reading impedance…") }
            is ScaleEvent.Impedance -> update { copy(adc = event.adc, algorithmId = event.algorithmId, status = "Impedance ${event.adc} Ω") }
            is ScaleEvent.ImpedanceFailed -> update { copy(status = "Impedance failed. Weight still saved.") }
            is ScaleEvent.RequestUser -> currentUser?.let { writeA7(AilinkCommands.userReply(it)) }
            is ScaleEvent.BodyFatPart -> {
                if (event.composition.bodyFatPercent != null) fatA = event.composition
                if (event.composition.waterPercent != null) fatB = event.composition
                mergeFat()
            }
            is ScaleEvent.HeartRate -> update { copy(heartRate = event.bpm) }
            is ScaleEvent.Temperature -> update { copy(temperatureC = event.celsius) }
            is ScaleEvent.MeasurementComplete -> update {
                copy(phase = LinkPhase.Done, status = "Done")
            }
            is ScaleEvent.Error -> update { copy(error = "Scale error ${event.code}") }
            else -> Unit
        }
    }

    private fun mergeFat() {
        val weight = _session.value.stableWeightKg ?: return
        val height = currentUser?.heightCm ?: return
        val merged = PartialFat(
            bodyFatPercent = fatA.bodyFatPercent,
            subcutaneousFatPercent = fatA.subcutaneousFatPercent,
            visceralFat = fatA.visceralFat,
            musclePercent = fatA.musclePercent,
            bmrKcal = fatA.bmrKcal,
            bodyAge = fatA.bodyAge,
            boneMassKg = fatB.boneMassKg,
            waterPercent = fatB.waterPercent,
            proteinPercent = fatB.proteinPercent,
            heartRate = fatB.heartRate,
        )
        merged.toComposition(weight, height)?.let { comp ->
            update { copy(composition = comp, heartRate = merged.heartRate ?: heartRate) }
        }
    }

    private suspend fun onReady() {
        writeA6(AilinkFrames.wrapA6(AilinkFrames.timeSyncPayload()))
        delay(80)
        writeA6(AilinkFrames.wrapA6(AilinkCommands.requestVersion()))
        delay(80)
        allUsers.forEach { user ->
            writeA6(AilinkFrames.wrapA6(AilinkCommands.userListEntry(user)))
            delay(60)
        }
        writeA6(AilinkFrames.wrapA6(AilinkCommands.userListDone()))
    }

    private fun startHandshake() {
        update { copy(phase = LinkPhase.Handshaking, status = "Handshaking…") }
        val key = AilinkFrames.randomKey()
        handshakeKey = key
        writeA6(AilinkFrames.handshakeInit(key))
        finishGattOp()
        scope.launch {
            delay(8000)
            if (handshakeDone.complete(false)) {
                update { copy(phase = LinkPhase.Failed, status = "Handshake timed out", error = "No reply from scale") }
            }
        }
    }

    private fun enqueue(op: () -> Unit) {
        gattQueue.add(op)
        if (!gattBusy) pumpGatt()
    }

    private fun finishGattOp() {
        gattBusy = false
        pumpGatt()
    }

    private fun pumpGatt() {
        if (gattBusy) return
        val next = gattQueue.removeFirstOrNull() ?: return
        gattBusy = true
        next()
    }

    @SuppressLint("MissingPermission")
    private fun enableNotify(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic?) {
        if (characteristic == null) {
            finishGattOp()
            return
        }
        gatt.setCharacteristicNotification(characteristic, true)
        val cccd = characteristic.getDescriptor(UUID.fromString(AilinkUuids.CCCD))
        if (cccd == null) {
            finishGattOp()
            return
        }
        val value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        if (Build.VERSION.SDK_INT >= 33) {
            gatt.writeDescriptor(cccd, value)
        } else {
            @Suppress("DEPRECATION")
            cccd.value = value
            @Suppress("DEPRECATION")
            gatt.writeDescriptor(cccd)
        }
    }

    @SuppressLint("MissingPermission")
    private fun writeA6(value: ByteArray) {
        val gatt = gatt ?: return
        val ch = writeA6 ?: return
        write(gatt, ch, value)
    }

    @SuppressLint("MissingPermission")
    private fun writeA7(payload: ByteArray) {
        val gatt = gatt ?: return
        val ch = writeA7 ?: return
        val encrypted = AilinkFrames.encryptA7(cid, macDisplay, payload)
        val frame = AilinkFrames.wrapA7(cid, encrypted)
        write(gatt, ch, frame)
    }

    @SuppressLint("MissingPermission")
    private fun write(gatt: BluetoothGatt, ch: BluetoothGattCharacteristic, value: ByteArray) {
        if (Build.VERSION.SDK_INT >= 33) {
            gatt.writeCharacteristic(ch, value, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE)
        } else {
            @Suppress("DEPRECATION")
            ch.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            @Suppress("DEPRECATION")
            ch.value = value
            @Suppress("DEPRECATION")
            gatt.writeCharacteristic(ch)
        }
    }

    fun pushCurrentUserAfterWeigh() {
        val user = currentUser ?: return
        val s = _session.value
        val updated = user.copy(
            lastWeightKg = s.stableWeightKg ?: user.lastWeightKg,
            lastAdc = s.adc ?: user.lastAdc,
        )
        writeA6(AilinkFrames.wrapA6(AilinkCommands.updateCurrentUser(updated)))
    }

    fun requestHistory() {
        writeA6(AilinkFrames.wrapA6(AilinkCommands.requestHistory()))
    }

    fun setUnit(unit: dev.anxkhn.localscale.domain.WeightUnit) {
        writeA7(AilinkCommands.setUnit(unit))
    }

    private fun emit(event: ScaleEvent) {
        _events.tryEmit(event)
    }

    private fun update(block: LiveSession.() -> LiveSession) {
        _session.value = _session.value.block()
    }

}
