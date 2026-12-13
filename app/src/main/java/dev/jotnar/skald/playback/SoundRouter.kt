package dev.jotnar.skald.playback

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import dev.jotnar.skald.data.eq.EqStore

/**
 * Sigue por qué salida suena el audio (lienzo "Sound by device", aprobado) y la apunta en [EqStore]:
 * así cada salida usa su ecualizador, nivelado y crossfade.
 */
class SoundRouter(context: Context, private val store: EqStore) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = refresh()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = refresh()
    }

    init {
        audio.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        refresh()
    }

    fun refresh() {
        val d = pick(audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()) ?: return
        val (kind, generic) = describe(d.type)
        val name = if (d.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) "Phone speaker" else d.productName?.toString()?.takeIf { it.isNotBlank() } ?: generic
        store.connected("${d.type}:$name", name, kind)
    }

    fun close() = audio.unregisterAudioDeviceCallback(callback)

    companion object {
        /** Prioridad igual que la de Android: USB, cable, Bluetooth y, si no, el altavoz. */
        private val order = listOf(
            AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_HEARING_AID,
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
        )

        fun pick(devices: List<AudioDeviceInfo>): AudioDeviceInfo? =
            order.firstNotNullOfOrNull { t -> devices.firstOrNull { it.type == t } }

        /** Tipo para mostrar ("Bluetooth") y nombre si el aparato no da uno. */
        fun describe(type: Int): Pair<String, String> = when (type) {
            AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE -> "USB" to "USB audio"
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired" to "Wired headphones"
            AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth" to "Bluetooth"
            AudioDeviceInfo.TYPE_HEARING_AID -> "Hearing aid" to "Hearing aid"
            else -> "Built-in" to "Phone speaker"
        }
    }
}
