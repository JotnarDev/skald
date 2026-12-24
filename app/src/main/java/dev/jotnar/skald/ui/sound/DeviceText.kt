package dev.jotnar.skald.ui.sound

import dev.jotnar.skald.R
import dev.jotnar.skald.data.settings.Levelling
import dev.jotnar.skald.l10n.str

/** Nombres y tipos genéricos que pone [dev.jotnar.skald.playback.SoundRouter], en el idioma de la app. */
fun deviceText(value: String): String = when (value) {
    "Phone speaker" -> str(R.string.device_phone_speaker)
    "USB audio" -> str(R.string.device_usb_audio)
    "Wired headphones" -> str(R.string.device_wired_headphones)
    "Wired" -> str(R.string.device_wired)
    "Hearing aid" -> str(R.string.device_hearing_aid)
    "Built-in" -> str(R.string.device_built_in)
    else -> value
}

val Levelling.label: String
    get() = str(
        when (this) {
            Levelling.Off -> R.string.levelling_mode_off
            Levelling.Auto -> R.string.levelling_mode_auto
            Levelling.Track -> R.string.levelling_mode_track
            Levelling.Album -> R.string.levelling_mode_album
        },
    )
