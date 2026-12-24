package dev.jotnar.skald.ui.rd

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import dev.jotnar.skald.ui.fadeThrough
import dev.jotnar.skald.ui.player.LocalPlayer

/** Se pliega la barra cuando el contenido baja y se despliega cuando sube (nota de movimiento 1). */
class BarFold : NestedScrollConnection {
    var collapsed by mutableStateOf(false)
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (available.y < -6f) collapsed = true else if (available.y > 6f) collapsed = false
        return Offset.Zero
    }
}

/** Relleno de abajo para las listas: la barra desplegada, la del sistema y un poco de aire. */
@Composable
fun rdBottomPadding(): androidx.compose.ui.unit.Dp {
    val mini = LocalPlayer.current.current != null && !LocalSidePlayerOpen.current
    return WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 8.dp + rdBarHeight(false, mini) + 20.dp
}

/**
 * Inicio del teléfono: cada pestaña dibuja su propia cabecera (se va con el scroll) y la barra
 * flotante queda encima, abajo.
 */
@Composable
fun RdMainShell(
    tabs: List<RdTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onSearch: () -> Unit,
    onOpenPlayer: () -> Unit,
    content: @Composable (tab: Int, PaddingValues) -> Unit,
) {
    val fold = remember { BarFold() }
    LaunchedEffect(selected) { fold.collapsed = false }
    val bottom = rdBottomPadding()
    Surface(color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onSurface, modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().nestedScroll(fold)) {
            CompositionLocalProvider(LocalBarSpace provides bottom) {
                AnimatedContent(selected, transitionSpec = { fadeThrough() }, label = "rdTabs") { tab ->
                    Box(Modifier.fillMaxSize()) { content(tab, PaddingValues(bottom = bottom)) }
                }
            }
            RdFloatingBar(
                tabs, selected, fold.collapsed,
                onSelect = { if (it == selected) fold.collapsed = false else onSelect(it) },
                onExpand = { fold.collapsed = false },
                onSearch = onSearch, onOpenPlayer = onOpenPlayer,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}
