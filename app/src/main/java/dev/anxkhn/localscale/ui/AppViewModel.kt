package dev.anxkhn.localscale.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.anxkhn.localscale.LocalScaleApp
import dev.anxkhn.localscale.ble.BroadcastReading
import dev.anxkhn.localscale.ble.FoundScale
import dev.anxkhn.localscale.ble.LinkPhase
import dev.anxkhn.localscale.ble.LiveSession
import dev.anxkhn.localscale.ble.ScaleEvent
import dev.anxkhn.localscale.ble.ScaleUserPacket
import dev.anxkhn.localscale.data.AppSettings
import dev.anxkhn.localscale.data.export.Backup
import dev.anxkhn.localscale.data.model.MeasurementEntity
import dev.anxkhn.localscale.data.model.ProfileEntity
import dev.anxkhn.localscale.domain.HeightUnit
import dev.anxkhn.localscale.domain.JinghuaweiAlgorithm
import dev.anxkhn.localscale.domain.MetricMath
import dev.anxkhn.localscale.domain.Sex
import dev.anxkhn.localscale.domain.UserMode
import dev.anxkhn.localscale.domain.WeightUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeState(
    val settings: AppSettings = AppSettings(),
    val profiles: List<ProfileEntity> = emptyList(),
    val active: ProfileEntity? = null,
    val latest: MeasurementEntity? = null,
    val history: List<MeasurementEntity> = emptyList(),
    val session: LiveSession = LiveSession(),
    val found: List<FoundScale> = emptyList(),
    val scanning: Boolean = false,
    val needsOnboarding: Boolean = true,
    val ready: Boolean = false,
)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as LocalScaleApp
    private val db = app.db
    private var scanJob: Job? = null

    val session = app.scale.session
    val found = MutableStateFlow<List<FoundScale>>(emptyList())
    val scanning = MutableStateFlow(false)
    val scanError = MutableStateFlow<String?>(null)
    private var pinnedBroadcast: String? = null

    private val profiles = db.profiles().observeAll()
    private val settings = app.settings.settings

    @OptIn(ExperimentalCoroutinesApi::class)
    val home: StateFlow<HomeState> = combine(settings, profiles, session, found, scanning) { s, p, sess, f, sc ->
        Triple(s, p, Triple(sess, f, sc))
    }.flatMapLatest { (s, p, extra) ->
        val (sess, f, sc) = extra
        val active = p.firstOrNull { it.id == s.activeProfileId } ?: p.firstOrNull()
        if (active == null) {
            flowOf(
                HomeState(
                    settings = s,
                    profiles = p,
                    session = sess,
                    found = f,
                    scanning = sc,
                    needsOnboarding = true,
                    ready = true,
                ),
            )
        } else {
            combine(
                db.measurements().observeLatest(active.id),
                db.measurements().observeForProfile(active.id),
            ) { latest, hist ->
                HomeState(
                    settings = s,
                    profiles = p,
                    active = active,
                    latest = latest,
                    history = hist,
                    session = sess,
                    found = f,
                    scanning = sc,
                    needsOnboarding = false,
                    ready = true,
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

    init {
        viewModelScope.launch {
            app.scale.events.collect { event ->
                if (event is ScaleEvent.MeasurementComplete ||
                    (event is ScaleEvent.Impedance && session.value.stableWeightKg != null)
                ) {
                    persistIfReady()
                }
            }
        }
    }

    fun bluetoothOn(): Boolean = app.scanner.isBluetoothOn()

    fun startScan() {
        scanJob?.cancel()
        found.value = emptyList()
        scanError.value = null
        if (!app.scanner.isBluetoothOn()) {
            scanning.value = false
            scanError.value = "Bluetooth is off. Turn it on, step on the scale, then scan."
            return
        }
        scanning.value = true
        scanJob = viewModelScope.launch {
            try {
                app.scanner.scan().collect { list ->
                    found.value = list
                    list.forEach { device ->
                        device.reading?.let { applyBroadcast(it, device) }
                    }
                }
            } catch (_: CancellationException) {
                throw CancellationException()
            } catch (e: Exception) {
                scanError.value = e.message ?: "Scan failed"
            } finally {
                scanning.value = false
            }
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        scanning.value = false
    }

    fun connect(scale: FoundScale) {
        scanError.value = null
        viewModelScope.launch {
            app.settings.setPairedScale(scale.address, scale.name, scale.cid)
            if (scale.broadcast || scale.reading != null || scale.name.startsWith("LYE", true)) {
                pinnedBroadcast = scale.address
                app.scale.markBroadcastListening(scale.name)
                scale.reading?.let { applyBroadcast(it, scale) }
                if (!scanning.value) startScan()
                return@launch
            }
            stopScan()
            delay(400)
            val state = home.value
            app.scale.allUsers = state.profiles.map { it.toPacket() }
            app.scale.currentUser = state.active?.toPacket()
            app.scale.connect(scale.address, scale.macDisplay, scale.cid)
        }
    }

    private fun applyBroadcast(reading: BroadcastReading, device: FoundScale) {
        if (pinnedBroadcast != null && pinnedBroadcast != reading.address) return
        pinnedBroadcast = reading.address
        app.scale.applyBroadcast(reading)
        if (reading.weightKg in 5.0..250.0) {
            pendingWeigh.value = PendingWeigh(
                weightKg = reading.weightKg,
                adc = reading.adc.takeIf { it in 1..1000 },
                algorithmId = reading.algorithmId,
            )
        }
    }

    data class PendingWeigh(val weightKg: Double, val adc: Int?, val algorithmId: Int?)

    val pendingWeigh = MutableStateFlow<PendingWeigh?>(null)
    val lastSaveMessage = MutableStateFlow<String?>(null)

    fun savePending(contextLabel: String?, onSaved: (Long) -> Unit = {}) {
        val pending = pendingWeigh.value ?: run {
            val kg = session.value.stableWeightKg ?: session.value.liveWeightKg
            if (kg == null || kg !in 5.0..250.0) return
            PendingWeigh(kg, session.value.adc, session.value.algorithmId)
        }
        val profile = home.value.active ?: return
        pendingWeigh.value = null
        viewModelScope.launch {
            val id = db.measurements().insert(
                MeasurementEntity.fromReading(
                    profile = profile,
                    takenAt = System.currentTimeMillis(),
                    weightKg = pending.weightKg,
                    adc = pending.adc,
                    algorithmId = pending.algorithmId,
                    heartRate = session.value.heartRate,
                    temperatureC = session.value.temperatureC,
                    scaleComposition = session.value.composition,
                    note = contextLabel,
                ),
            )
            db.profiles().update(profile.copy(lastWeightKg = pending.weightKg, lastAdc = pending.adc ?: profile.lastAdc))
            app.scale.resetIdle()
            lastSaveMessage.value = "Saved ${"%.1f".format(pending.weightKg)} kg for ${profile.name}"
            onSaved(id)
        }
    }

    suspend fun measurement(id: Long): MeasurementEntity? = db.measurements().get(id)

    fun disconnect() = app.scale.disconnect()

    fun selectProfile(id: Long) {
        viewModelScope.launch { app.settings.setActiveProfile(id) }
    }

    fun saveProfile(
        existing: ProfileEntity?,
        name: String,
        sex: Sex,
        birthdayEpochDay: Long,
        heightCm: Int,
        mode: UserMode,
        goal: Double?,
        colorIndex: Int,
    ) {
        viewModelScope.launch {
            if (existing == null) {
                val count = db.profiles().count()
                if (count >= 8) return@launch
                val used = db.profiles().getAll().map { it.slot }.toSet()
                val slot = (1..8).first { it !in used }
                val id = db.profiles().insert(
                    ProfileEntity(
                        slot = slot,
                        name = name.trim().ifBlank { "Person $slot" },
                        sex = sex,
                        birthdayEpochDay = birthdayEpochDay,
                        heightCm = heightCm,
                        mode = mode,
                        goalWeightKg = goal,
                        colorIndex = colorIndex,
                    ),
                )
                app.settings.setActiveProfile(id)
            } else {
                db.profiles().update(
                    existing.copy(
                        name = name.trim().ifBlank { existing.name },
                        sex = sex,
                        birthdayEpochDay = birthdayEpochDay,
                        heightCm = heightCm,
                        mode = mode,
                        goalWeightKg = goal,
                        colorIndex = colorIndex,
                    ),
                )
            }
        }
    }

    fun deleteMeasurement(item: MeasurementEntity) {
        viewModelScope.launch { db.measurements().delete(item) }
    }

    fun addManual(weightKg: Double, note: String?) {
        viewModelScope.launch {
            val profile = home.value.active ?: return@launch
            db.measurements().insert(
                MeasurementEntity.fromReading(
                    profile = profile,
                    takenAt = System.currentTimeMillis(),
                    weightKg = weightKg,
                    adc = null,
                    algorithmId = null,
                    heartRate = null,
                    temperatureC = null,
                    scaleComposition = null,
                ).copy(source = "manual", note = note),
            )
        }
    }

    fun setUnit(unit: WeightUnit) {
        viewModelScope.launch {
            app.settings.setWeightUnit(unit)
            if (session.value.phase == LinkPhase.Ready || session.value.phase == LinkPhase.Measuring) {
                app.scale.setUnit(unit)
            }
        }
    }

    fun setHeightUnit(unit: HeightUnit) {
        viewModelScope.launch { app.settings.setHeightUnit(unit) }
    }

    fun setTheme(value: String) {
        viewModelScope.launch { app.settings.setTheme(value) }
    }

    fun forgetScale() {
        viewModelScope.launch { app.settings.clearPairedScale() }
    }

    suspend fun exportJson(): String {
        return Backup.toJson(db.profiles().getAll(), db.measurements().all())
    }

    suspend fun exportCsv(): String {
        return Backup.toCsv(db.profiles().getAll(), db.measurements().all())
    }

    private var lastSavedAt = 0L

    private fun persistIfReady() {
        val s = session.value
        val weight = s.stableWeightKg ?: return
        val now = System.currentTimeMillis()
        if (now - lastSavedAt < 4000) return
        lastSavedAt = now
        viewModelScope.launch {
            val profile = home.value.active ?: return@launch
            val age = MetricMath.ageFromBirthday(profile.birthdayEpochDay, now)
            val computed = s.composition ?: s.adc?.let {
                JinghuaweiAlgorithm.calculate(weight, it, profile.sex, age, profile.heightCm)
            }
            db.measurements().insert(
                MeasurementEntity.fromReading(
                    profile = profile,
                    takenAt = now,
                    weightKg = weight,
                    adc = s.adc,
                    algorithmId = s.algorithmId,
                    heartRate = s.heartRate,
                    temperatureC = s.temperatureC,
                    scaleComposition = computed,
                ),
            )
            db.profiles().update(profile.copy(lastWeightKg = weight, lastAdc = s.adc ?: profile.lastAdc))
            app.scale.currentUser = profile.copy(lastWeightKg = weight, lastAdc = s.adc ?: profile.lastAdc).toPacket()
            app.scale.pushCurrentUserAfterWeigh()
        }
    }

    private fun ProfileEntity.toPacket(): ScaleUserPacket {
        return ScaleUserPacket(
            id = slot.coerceIn(1, 8),
            sex = sex,
            age = MetricMath.ageFromBirthday(birthdayEpochDay),
            heightCm = heightCm,
            mode = mode,
            lastWeightKg = lastWeightKg,
            lastAdc = lastAdc,
        )
    }
}
