package dev.jotnar.skald.data.eq

import dev.jotnar.skald.data.settings.Levelling
import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

@Serializable enum class FilterType(val label: String) { LowShelf("Low shelf"), Peak("Peak"), HighShelf("High shelf") }

/** Un filtro del ecualizador paramétrico: frecuencia (Hz), ganancia (dB) y Q. */
@Serializable data class EqFilter(val type: FilterType, val freq: Double, val gain: Double, val q: Double)

/** Un ajuste completo: preamp (dB, para que los realces no saturen) y filtros. [source]: "AutoEQ · oratory1990". */
@Serializable data class EqPreset(val id: String, val name: String, val preamp: Double, val filters: List<EqFilter>, val source: String? = null) {
    val isFlat get() = filters.all { it.gain == 0.0 } && preamp == 0.0
}

/**
 * Lo que una salida de audio cambia respecto a lo general (lienzo "Sound by device", aprobado).
 * null = lo general; [eq] = OFF para apagarlo o el id de un ajuste.
 */
@Serializable data class DeviceProfile(
    val key: String,
    val name: String,
    val kind: String,
    val eq: String? = null,
    val levelling: Levelling? = null,
    val crossfade: Int? = null,
    val lastSeen: Long = 0,
) {
    companion object { const val OFF = "off" }
}

object Presets {
    val Flat = EqPreset("flat", "Flat", 0.0, emptyList())
    val BassBoost = EqPreset("bass", "Bass boost", -5.0, listOf(EqFilter(FilterType.LowShelf, 105.0, 6.0, 0.7)))
    val Treble = EqPreset("treble", "Treble", -4.0, listOf(EqFilter(FilterType.HighShelf, 8000.0, 5.0, 0.7)))
    val Vocal = EqPreset(
        "vocal", "Vocal", -3.0,
        listOf(EqFilter(FilterType.LowShelf, 120.0, -2.0, 0.7), EqFilter(FilterType.Peak, 2500.0, 3.0, 1.0), EqFilter(FilterType.Peak, 7000.0, -1.0, 2.0)),
    )
    val builtIn = listOf(Flat, BassBoost, Treble, Vocal)
    const val CUSTOM = "custom"
}

/** Coeficientes de un biquad (normalizados por a0), según el "Audio EQ Cookbook" de R. Bristow-Johnson. */
class Coeffs(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double)

fun EqFilter.coeffs(sampleRate: Int): Coeffs {
    val f = freq.coerceIn(10.0, sampleRate * 0.45)
    val a = 10.0.pow(gain / 40)
    val w = 2 * PI * f / sampleRate
    val cw = cos(w)
    val alpha = sin(w) / (2 * q.coerceAtLeast(0.05))
    val sa = 2 * sqrt(a) * alpha
    val (b0, b1, b2, a0, a1, a2) = when (type) {
        FilterType.Peak -> listOf(1 + alpha * a, -2 * cw, 1 - alpha * a, 1 + alpha / a, -2 * cw, 1 - alpha / a)
        FilterType.LowShelf -> listOf(
            a * ((a + 1) - (a - 1) * cw + sa), 2 * a * ((a - 1) - (a + 1) * cw), a * ((a + 1) - (a - 1) * cw - sa),
            (a + 1) + (a - 1) * cw + sa, -2 * ((a - 1) + (a + 1) * cw), (a + 1) + (a - 1) * cw - sa,
        )
        FilterType.HighShelf -> listOf(
            a * ((a + 1) + (a - 1) * cw + sa), -2 * a * ((a - 1) + (a + 1) * cw), a * ((a + 1) + (a - 1) * cw - sa),
            (a + 1) - (a - 1) * cw + sa, 2 * ((a - 1) - (a + 1) * cw), (a + 1) - (a - 1) * cw - sa,
        )
    }
    return Coeffs(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
}

private operator fun List<Double>.component6() = this[5]

/** Respuesta total en dB a la frecuencia [f] (para dibujar la curva), con el preamp incluido. */
fun EqPreset.responseDb(f: Double, sampleRate: Int = 48_000): Double {
    val w = 2 * PI * f / sampleRate
    val c1 = cos(w); val s1 = sin(w); val c2 = cos(2 * w); val s2 = sin(2 * w)
    var db = preamp
    for (flt in filters) {
        val k = flt.coeffs(sampleRate)
        val num = hypot(k.b0 + k.b1 * c1 + k.b2 * c2, -(k.b1 * s1 + k.b2 * s2))
        val den = hypot(1 + k.a1 * c1 + k.a2 * c2, -(k.a1 * s1 + k.a2 * s2))
        db += 20 * log10(num / den)
    }
    return db
}

/**
 * Lee un ParametricEQ.txt de AutoEq o de Equalizer APO:
 * "Preamp: -6.2 dB" y "Filter 1: ON LSC Fc 105 Hz Gain 3.4 dB Q 0.70" (PK, LSC/LS, HSC/HS). Null si no hay filtros.
 */
fun parseParametricEq(text: String, id: String, name: String, source: String?): EqPreset? {
    var preamp = 0.0
    val filters = mutableListOf<EqFilter>()
    val num = """(-?\d+(?:[.,]\d+)?)"""
    val filterRe = Regex("""Filter\s*\d*:\s*ON\s+(PK|PEQ|LSC|LS|LSQ|HSC|HS|HSQ)\s+Fc\s+$num\s*Hz\s+Gain\s+$num\s*dB(?:\s+Q\s+$num)?""", RegexOption.IGNORE_CASE)
    val preampRe = Regex("""Preamp:\s*$num\s*dB""", RegexOption.IGNORE_CASE)
    fun d(s: String) = s.replace(',', '.').toDouble()
    for (line in text.lineSequence()) {
        preampRe.find(line)?.let { preamp = d(it.groupValues[1]) }
        filterRe.find(line)?.let { m ->
            val type = when (m.groupValues[1].uppercase()) { "LSC", "LS", "LSQ" -> FilterType.LowShelf; "HSC", "HS", "HSQ" -> FilterType.HighShelf; else -> FilterType.Peak }
            val q = m.groupValues[4].takeIf { it.isNotEmpty() }?.let(::d) ?: 0.7
            filters += EqFilter(type, d(m.groupValues[2]), d(m.groupValues[3]), q)
        }
    }
    return if (filters.isEmpty()) null else EqPreset(id, name, preamp, filters, source)
}

/** Preamp que evita saturar: lo justo para que el punto más alto de la curva quede en 0 dB. */
fun EqPreset.safePreamp(): Double {
    val peak = (0..120).maxOf { i -> copy(preamp = 0.0).responseDb(20 * 1000.0.pow(i / 120.0)) }
    return -peak.coerceAtLeast(0.0)
}
