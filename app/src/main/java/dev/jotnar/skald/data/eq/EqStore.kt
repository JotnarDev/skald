package dev.jotnar.skald.data.eq

import dev.jotnar.skald.core.suspendRunCatching
import dev.jotnar.skald.core.io.writeAtomic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json
import java.io.File

/** Ecualizador y perfiles por salida (fase 5). Solo en este teléfono. */
@Serializable
data class EqState(
    val enabled: Boolean = false,
    val selected: String = Presets.Flat.id,
    /** Los del usuario: "Custom" e importados (AutoEq o archivo). */
    val saved: List<EqPreset> = emptyList(),
    val devices: List<DeviceProfile> = emptyList(),
    /** Consola de sonido: realce de graves 0–100 %, anchura estéreo 0–200 % (100 = tal cual), balance −100…100. */
    val bass: Int = 0,
    val width: Int = 100,
    val balance: Int = 0,
    /** Salida por la que suena ahora (no se guarda). */
    @Transient val current: String? = null,
) {
    val presets get() = saved.filter { it.id != Presets.CUSTOM } + Presets.builtIn + saved.filter { it.id == Presets.CUSTOM }
    fun preset(id: String?) = presets.firstOrNull { it.id == id }
    val selectedPreset get() = preset(selected) ?: Presets.Flat
    val currentDevice get() = devices.firstOrNull { it.key == current }

    /** El ajuste que suena por la salida actual (null = ecualizador apagado). */
    fun effective(): EqPreset? = when (val d = currentDevice?.eq) {
        null -> if (enabled) selectedPreset else null
        DeviceProfile.OFF -> null
        else -> preset(d) ?: if (enabled) selectedPreset else null
    }
}

class EqStore(private val file: File, private val json: Json, private val scope: CoroutineScope) {
    private val mutex = Mutex()
    private val _state = MutableStateFlow(EqState())
    val state: StateFlow<EqState> = _state

    init {
        scope.launch(Dispatchers.IO) {
            suspendRunCatching { json.decodeFromString(EqState.serializer(), file.readText()) }.getOrNull()?.let { saved ->
                _state.update { now -> saved.copy(current = now.current) }
            }
        }
    }

    private fun change(f: (EqState) -> EqState) {
        _state.update(f)
        scope.launch(Dispatchers.IO) {
            mutex.withLock { suspendRunCatching { file.parentFile?.mkdirs(); file.writeAtomic(json.encodeToString(EqState.serializer(), _state.value)) } }
        }
    }

    /** Copia importada: reemplaza todo menos la salida actual. */
    fun replace(saved: EqState) = change { now -> saved.copy(current = now.current) }

    fun setEnabled(on: Boolean) = change { it.copy(enabled = on) }
    fun setShape(bass: Int? = null, width: Int? = null, balance: Int? = null) = change { s ->
        s.copy(bass = (bass ?: s.bass).coerceIn(0, 100), width = (width ?: s.width).coerceIn(0, 200), balance = (balance ?: s.balance).coerceIn(-100, 100))
    }
    /** Consola: vuelve a lo neutro (ecualizador plano, sin graves extra, estéreo y balance tal cual). */
    fun resetConsole() = change { it.copy(selected = Presets.Flat.id, bass = 0, width = 100, balance = 0) }
    fun select(id: String) = change { it.copy(selected = id, enabled = true) }

    /** Guarda un ajuste del usuario (lo reemplaza si ya existe) y lo elige. */
    fun save(p: EqPreset, select: Boolean = true) = change { s ->
        s.copy(saved = s.saved.filter { it.id != p.id } + p, selected = if (select) p.id else s.selected, enabled = s.enabled || select)
    }

    fun delete(id: String) = change { s ->
        s.copy(
            saved = s.saved.filter { it.id != id },
            selected = if (s.selected == id) Presets.Flat.id else s.selected,
            devices = s.devices.map { if (it.eq == id) it.copy(eq = null) else it },
        )
    }

    /** La salida actual: la apunta (nombre al día) y la marca como actual. */
    fun connected(key: String, name: String, kind: String) = change { s ->
        val old = s.devices.firstOrNull { it.key == key }
        val d = (old ?: DeviceProfile(key, name, kind)).copy(name = name, kind = kind, lastSeen = System.currentTimeMillis())
        s.copy(devices = s.devices.filter { it.key != key } + d, current = key)
    }

    fun updateDevice(key: String, f: (DeviceProfile) -> DeviceProfile) = change { s -> s.copy(devices = s.devices.map { if (it.key == key) f(it) else it }) }
    fun forget(key: String) = change { s -> s.copy(devices = s.devices.filter { it.key != key }) }
}
