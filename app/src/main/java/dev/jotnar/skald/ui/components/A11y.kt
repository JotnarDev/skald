package dev.jotnar.skald.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str

/**
 * Para las barras dibujadas a mano: el lector de pantalla las anuncia como deslizadores y las puede mover
 * (con los botones de volumen en TalkBack). [state] es lo que se lee en lugar del porcentaje.
 */
fun Modifier.a11ySlider(
    label: String,
    value: Float,
    onSet: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    state: String? = null,
): Modifier = semantics {
    contentDescription = label
    if (state != null) stateDescription = state
    progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(range), range, steps)
    setProgress { v -> onSet(v.coerceIn(range)); true }
}

/** Reordenar sin arrastrar: "Subir" y "Bajar" en el menú de acciones del lector de pantalla. */
fun Modifier.a11yReorder(up: (() -> Unit)?, down: (() -> Unit)?): Modifier = semantics(mergeDescendants = true) {
    customActions = listOfNotNull(
        up?.let { CustomAccessibilityAction(str(R.string.move_up)) { it(); true } },
        down?.let { CustomAccessibilityAction(str(R.string.move_down)) { it(); true } },
    )
}
