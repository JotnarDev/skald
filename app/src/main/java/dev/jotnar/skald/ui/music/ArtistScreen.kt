package dev.jotnar.skald.ui.music

import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.plural
import dev.jotnar.skald.core.suspendRunCatching
import androidx.compose.material.icons.rounded.Radio
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import dev.jotnar.skald.data.music.Artist
import dev.jotnar.skald.ui.components.LocalLayout
import dev.jotnar.skald.ui.components.focusFrame
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.jotnar.skald.data.music.ArtistDetail
import dev.jotnar.skald.ui.components.Cover
import dev.jotnar.skald.ui.components.entrance
import dev.jotnar.skald.ui.components.rise
import dev.jotnar.skald.ui.player.FavoriteRed
import dev.jotnar.skald.ui.player.LocalPlayer
import dev.jotnar.skald.ui.setup.pressScale
import dev.jotnar.skald.ui.theme.CoverTheme
import dev.jotnar.skald.ui.theme.GoogleSans
import dev.jotnar.skald.ui.theme.GoogleSansRounded
import kotlinx.coroutines.launch

/**
 * Artista (lienzo "Artist", aprobado): imagen de 400 dp que se funde con el fondo y se desplaza más
 * despacio al hacer scroll; encima, el logo del grupo si existe (si no, el nombre con la fuente de
 * la app). Play y Shuffle, canciones más escuchadas, álbumes y artistas similares.
 */
@Composable
fun ArtistScreen(vm: ArtistViewModel, onBack: () -> Unit, onAlbum: (String) -> Unit, onArtist: (String) -> Unit, bottomBar: @Composable () -> Unit) {
    val detail = (vm.state as? Loadable.Ready)?.value
    val context = LocalContext.current
    LaunchedEffect(vm.starError) {
        if (vm.starError) { Toast.makeText(context, str(R.string.couldnt_save_the_favourite), Toast.LENGTH_SHORT).show(); vm.starError = false }
    }
    CoverTheme(detail?.image, dark = true) {
        val c = MaterialTheme.colorScheme
        Scaffold(containerColor = c.surface, contentColor = c.onSurface, bottomBar = bottomBar) { padding ->
            val list = rememberLazyListState()
            val slot = remember { NameSlot() }
            var logoFailed by remember(vm.logo) { mutableStateOf(false) }
            val logo = vm.logo?.takeIf { !logoFailed }
            var rootTop by remember { mutableFloatStateOf(0f) }
            // Tele y tablet en horizontal: dos columnas en vez de la foto a pantalla completa.
            val layout = LocalLayout.current
            Box(Modifier.fillMaxSize().onGloballyPositioned { rootTop = it.positionInWindow().y }) {
                when (val s = vm.state) {
                    Loadable.Loading -> CenteredLoading()
                    is Loadable.Failed -> ErrorMessage(s.message, vm::load)
                    is Loadable.Ready -> if (layout.tv) {
                        ArtistTv(vm, s.value, padding, logo, { logoFailed = true }, onAlbum, onArtist)
                    } else ArtistContent(vm, s.value, padding, list, onAlbum, onArtist) {
                        // Hueco invisible del nombre: mide su sitio para el logo que viaja.
                        ArtistName(s.value.artist.name, logo, { logoFailed = true }, Modifier.graphicsLayer { alpha = 0f }.onGloballyPositioned {
                            slot.top = it.positionInWindow().y - rootTop
                            slot.height = it.size.height.toFloat()
                        })
                    }
                }
                // Barra superior: fija, con una sombra suave para que se lea sobre fotos claras.
                if (!layout.tv) Box(Modifier.fillMaxWidth().height(120.dp).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent))))
                // Al pasar la foto, la barra toma el color del fondo para no quedar encima de la lista.
                val heroPx = with(LocalDensity.current) { 300.dp.toPx() }
                val solid by remember { androidx.compose.runtime.derivedStateOf { if (list.firstVisibleItemIndex > 0) 1f else (list.firstVisibleItemScrollOffset / heroPx).coerceIn(0f, 1f) } }
                if (!layout.tv) Box(Modifier.fillMaxWidth().graphicsLayer { alpha = solid }.background(c.surface).statusBarsPadding().height(64.dp))
                if (detail != null && !layout.tv) CollapsingName(detail.artist.name, logo, { logoFailed = true }, slot, list)
                Row(Modifier.statusBarsPadding().height(64.dp).fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = str(R.string.back), tint = Color.White) }
                    Spacer(Modifier.weight(1f))
                    if (detail != null && vm.canStar) {
                        val scale by animateFloatAsState(if (vm.starred) 1f else 0.9f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "heart")
                        IconButton(onClick = vm::toggleStar) {
                            Icon(
                                if (vm.starred) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = if (vm.starred) str(R.string.remove_from_favourites) else str(R.string.add_to_favourites),
                                tint = if (vm.starred) FavoriteRed else Color.White,
                                modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale },
                            )
                        }
                    }
                    if (detail != null) ArtistMenu(vm, detail)
                }
            }
        }
    }
}

@Composable
private fun ArtistMenu(vm: ArtistViewModel, d: ArtistDetail) {
    val player = LocalPlayer.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = str(R.string.more), tint = Color.White) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(str(R.string.play_top_songs_next)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) },
                enabled = d.topTracks.isNotEmpty(), onClick = { open = false; player.playNext(d.topTracks) },
            )
            DropdownMenuItem(
                text = { Text(str(R.string.add_all_songs_to_queue)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                onClick = { open = false; scope.launch { player.addToQueue(vm.allTracks(d)) } },
            )
        }
    }
}

@Composable
private fun ArtistContent(
    vm: ArtistViewModel, d: ArtistDetail, padding: PaddingValues, list: androidx.compose.foundation.lazy.LazyListState,
    onAlbum: (String) -> Unit, onArtist: (String) -> Unit,
    name: @Composable () -> Unit,
) {
    val player = LocalPlayer.current
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    val m = MaterialTheme.motionScheme
    val px = with(LocalDensity.current) { 24.dp.toPx() }
    val parts = List(5) { entrance(80L + it * 60L, m.defaultSpatialSpec()) }
    val songs = d.albums.sumOf { it.songCount }
    LazyColumn(state = list, contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 24.dp), modifier = Modifier.fillMaxSize()) {
        item(key = "hero") {
            Box(Modifier.fillMaxWidth().height(400.dp).clipToBounds()) {
                // Parallax: la foto sube a la mitad de velocidad.
                Cover(
                    d.image,
                    Modifier.fillMaxSize().graphicsLayer {
                        if (list.firstVisibleItemIndex == 0) translationY = list.firstVisibleItemScrollOffset * 0.5f
                    },
                    RoundedCornerShape(0.dp), Icons.Rounded.Person,
                )
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(220.dp)
                        .background(Brush.verticalGradient(0f to Color.Transparent, 0.55f to c.surface.copy(alpha = 0.75f), 1f to c.surface)),
                )
                Column(Modifier.align(Alignment.BottomStart).padding(start = 20.dp, end = 20.dp, bottom = 8.dp).rise(parts[0].value, px)) {
                    name()
                    Text(
                        listOfNotNull(
                            plural(R.plurals.albums, d.albums.size),
                            songs.takeIf { it > 0 }?.let { plural(R.plurals.songs, it) },
                        ).joinToString(" · "),
                        fontFamily = GoogleSans, fontSize = 14.sp, lineHeight = 20.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
        item(key = "actions") {
            ArtistActions(vm, d, Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp).rise(parts[1].value, px))
        }
        if (d.topTracks.isNotEmpty()) {
            item(key = "topTitle") { SectionTitle(str(R.string.top_songs), Modifier.rise(parts[2].value, px)) }
            itemsIndexed(d.topTracks.take(5), key = { _, t -> "top" + t.id }) { i, t ->
                SongRow(
                    t, formatDuration(t.durationMs), player.current?.id == t.id, player.isPlaying,
                    onClick = { player.play(d.topTracks, i) }, onAlbum = onAlbum, modifier = Modifier.rise(parts[2].value, px),
                )
            }
        }
        if (d.albums.isNotEmpty()) {
            item(key = "albums") {
                Column(Modifier.rise(parts[3].value, px)) {
                    SectionTitle(str(R.string.albums))
                    CoverFlow(d.albums, onAlbum, Modifier.padding(top = 4.dp))
                }
            }
        }
        if (d.similar.isNotEmpty()) {
            item(key = "similar") {
                Column(Modifier.rise(parts[4].value, px)) {
                    SectionTitle(str(R.string.similar_artists))
                    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(d.similar, key = { "sim" + it.id }) { a -> SimilarArtist(a, onArtist) }
                    }
                }
            }
        }
    }
}

/** Play, Shuffle y Mix (si el servidor sabe hacer mezclas de este artista). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ArtistActions(vm: ArtistViewModel, d: ArtistDetail, modifier: Modifier = Modifier, playFocus: FocusRequester? = null) {
    val player = LocalPlayer.current
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HeroButton(
            Icons.Rounded.PlayArrow, str(R.string.play), c.primary, c.onPrimary, 28,
            modifier = if (playFocus != null) Modifier.focusRequester(playFocus) else Modifier,
        ) {
            // Sin canciones populares (artistas pequeños o del teléfono): todas, álbum por álbum.
            if (d.topTracks.isNotEmpty()) player.play(d.topTracks) else scope.launch { player.play(vm.allTracks(d)) }
        }
        HeroButton(Icons.Rounded.Shuffle, str(R.string.shuffle), c.secondaryContainer, c.onSecondaryContainer, 16) {
            scope.launch { player.play(vm.allTracks(d), shuffled = true) }
        }
        if (canMix(d.artist.id)) {
            val startMix = rememberStartMix()
            HeroButton(Icons.Rounded.Radio, str(R.string.mix), c.secondaryContainer, c.onSecondaryContainer, 16) {
                startMix(MixSeed(d.artist.id, d.artist.name, d.artist.name))
            }
        }
    }
}

/** Artista parecido: foto redonda y nombre; con el mando, un marco marca el foco. */
@Composable
private fun SimilarArtist(a: Artist, onArtist: (String) -> Unit) {
    val source = remember { MutableInteractionSource() }
    Column(
        Modifier.width(96.dp).clickable(interactionSource = source, indication = null) { onArtist(a.id) },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Cover(a.cover, Modifier.size(96.dp).focusFrame(source, CircleShape), CircleShape, Icons.Rounded.Person)
        Text(a.name, fontFamily = GoogleSans, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight(550), maxLines = 2,
            textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
    }
}

/**
 * Artista en la tele: la foto queda fija de fondo (a la derecha, fundida con el color de la pantalla)
 * y nada se desplaza, así el foco nunca la saca de la vista. Arriba a la izquierda el logo (o el
 * nombre), los datos y Play / Shuffle / Mix (foco inicial en Play); abajo, "Albums" en Cover Flow
 * (◀ ▶ y OK) o "Similar artists", según la pestaña. ↑ y ↓ pasan de los botones a las pestañas y al
 * carrusel.
 */
@Composable
private fun ArtistTv(
    vm: ArtistViewModel, d: ArtistDetail, padding: PaddingValues, logo: String?, onLogoError: () -> Unit,
    onAlbum: (String) -> Unit, onArtist: (String) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val songs = d.albums.sumOf { it.songCount }
    val playFocus = remember { FocusRequester() }
    LaunchedEffect(d.artist.id) { kotlinx.coroutines.delay(80); suspendRunCatching { playFocus.requestFocus() } }
    val disco = vm.discography
    // Lo que falta y lo anunciado, en una fila más (sin reproducir: abre una ficha).
    val missing = disco?.let { it.missing + it.upcoming }.orEmpty()
    val tabs = buildList {
        if (d.albums.isNotEmpty()) add(str(R.string.albums)); if (d.similar.isNotEmpty()) add(str(R.string.similar_artists))
        if (missing.isNotEmpty()) add(str(R.string.not_in_your_library))
    }
    var tab by remember(d.artist.id) { mutableStateOf(0) }
    var release by remember { mutableStateOf<dev.jotnar.skald.data.music.ReleaseGroup?>(null) }
    release?.let { TvReleaseDialog(it) { release = null } }
    Box(Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding())) {
        Cover(d.image, Modifier.align(Alignment.TopEnd).fillMaxWidth(0.72f).fillMaxHeight(), androidx.compose.ui.graphics.RectangleShape, Icons.Rounded.Person)
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(0f to c.surface, 0.28f to c.surface, 0.55f to c.surface.copy(alpha = 0.6f), 0.85f to Color.Transparent)))
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 0.62f to c.surface.copy(alpha = 0.85f), 1f to c.surface)))
        Column(Modifier.fillMaxSize().padding(start = 40.dp, top = 36.dp)) {
            Column(Modifier.width(500.dp)) {
                ArtistName(d.artist.name, logo, onLogoError)
                Text(
                    listOfNotNull(
                        plural(R.plurals.albums, d.albums.size),
                        songs.takeIf { it > 0 }?.let { plural(R.plurals.songs, it) },
                        dev.jotnar.skald.ui.rd.discographyLabel(disco),
                    ).joinToString(" · "),
                    fontFamily = GoogleSans, fontSize = 15.sp, lineHeight = 20.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp),
                )
                ArtistActions(vm, d, Modifier.padding(top = 18.dp), playFocus)
            }
            Spacer(Modifier.weight(1f))
            if (tabs.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    tabs.forEachIndexed { i, t -> TvTab(t, tab == i) { tab = i } }
                }
                Box(Modifier.fillMaxWidth().height(232.dp).padding(top = 10.dp, end = 40.dp)) {
                    when (tabs.getOrNull(tab)) {
                        str(R.string.albums) -> CoverFlow(d.albums, onAlbum, coverSize = 140.dp, reflectionHeight = 26.dp)
                        str(R.string.similar_artists) -> LazyRow(contentPadding = PaddingValues(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                            items(d.similar, key = { "sim" + it.id }) { a -> SimilarArtist(a, onArtist) }
                        }
                        str(R.string.not_in_your_library) -> LazyRow(contentPadding = PaddingValues(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                            items(missing, key = { "miss" + it.id }) { g -> TvMissing(g) { release = g } }
                        }
                    }
                }
            }
        }
    }
}

/** Pestaña de la tele (Albums / Similar artists): elegida con fondo tonal, blanca con el foco; el foco la elige. */
@Composable
private fun TvTab(label: String, selected: Boolean, onSelect: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    LaunchedEffect(focused) { if (focused) onSelect() }
    Surface(
        onClick = onSelect, interactionSource = source, shape = RoundedCornerShape(18.dp),
        color = when { focused -> c.onSurface; selected -> c.secondaryContainer; else -> Color.Transparent },
        contentColor = when { focused -> c.surface; selected -> c.onSecondaryContainer; else -> c.onSurfaceVariant },
        modifier = Modifier.height(36.dp),
    ) {
        Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Text(label, fontFamily = GoogleSans, fontSize = 15.sp, fontWeight = FontWeight(600))
        }
    }
}

/**
 * El nombre del artista: su logo (PNG transparente) si TheAudioDB lo tiene, alineado a la
 * izquierda y como mucho de 96 dp de alto; si no hay o no carga, el nombre en Google Sans redondeada.
 */
@Composable
private fun ArtistName(name: String, logo: String?, onLogoError: () -> Unit, modifier: Modifier = Modifier) {
    AnimatedContent(logo, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "logo", modifier = modifier) { url ->
        if (url != null) AsyncImage(
            model = url, contentDescription = name, contentScale = ContentScale.Fit, alignment = Alignment.BottomStart,
            onError = { onLogoError() },
            modifier = Modifier.fillMaxWidth(0.85f).heightIn(max = 96.dp),
        ) else Text(
            name, style = TextStyle(fontFamily = GoogleSansRounded, fontSize = 40.sp, lineHeight = 46.sp, fontWeight = FontWeight(650)),
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * El logo (o el nombre) que acompaña al scroll: sigue al hueco que deja en la cabecera y, cuando
 * la foto se va, encoge y se queda en la barra de arriba, al lado de la flecha de volver.
 */
@Composable
private fun CollapsingName(name: String, logo: String?, onLogoError: () -> Unit, slot: NameSlot, list: LazyListState) {
    val density = LocalDensity.current
    val m = MaterialTheme.motionScheme
    val enter = entrance(80L, m.defaultSpatialSpec())
    val statusTop = WindowInsets.statusBars.getTop(density).toFloat()
    with(density) {
        val barCenter = statusTop + 32.dp.toPx()
        val start = statusTop + 64.dp.toPx() + 72.dp.toPx() // empieza a encoger un poco antes de llegar a la barra
        val dist = 150.dp.toPx()
        Box(
            Modifier.fillMaxWidth().padding(end = 40.dp).graphicsLayer {
                // Alto propio del nombre/logo (sin escalar): al volver con la lista ya bajada, la
                // cabecera no se ha dibujado y su hueco no está medido.
                val h = (if (slot.height > 0f) slot.height else size.height).coerceAtLeast(1f)
                val raw = when {
                    list.firstVisibleItemIndex > 0 -> 1f
                    slot.top.isNaN() -> 0f
                    else -> ((start - slot.top) / dist).coerceIn(0f, 1f)
                }
                val t = FastOutSlowInEasing.transform(raw)
                val target = if (logo != null) (34.dp.toPx() / h).coerceAtMost(1f) else 0.5f
                val scale = 1f + (target - 1f) * t
                val y0 = if (slot.top.isNaN()) 0f else slot.top
                transformOrigin = TransformOrigin(0f, 0f)
                translationX = 20.dp.toPx() + (36.dp.toPx()) * t
                translationY = y0 + ((barCenter - h * target / 2f) - y0) * t
                scaleX = scale; scaleY = scale
                alpha = enter.value.coerceIn(0f, 1f) * if (slot.top.isNaN() && list.firstVisibleItemIndex == 0) 0f else 1f
            },
        ) { ArtistName(name, logo, onLogoError) }
    }
}

/** Dónde está el hueco del nombre en la cabecera (relativo a la pantalla del artista). */
private class NameSlot {
    var top by mutableFloatStateOf(Float.NaN)
    var height by mutableFloatStateOf(0f)
}

@Composable
private fun HeroButton(
    icon: ImageVector, label: String, container: Color, content: Color, radius: Int, enabled: Boolean = true,
    modifier: Modifier = Modifier, onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    // Con el mando: un borde claro marca el botón con el foco (el ripple apenas se ve).
    val focused by source.collectIsFocusedAsState()
    val scale by pressScale(source)
    val bg by animateColorAsState(if (enabled) container else container.copy(alpha = 0.4f), label = "btn")
    Surface(
        onClick = onClick, enabled = enabled, shape = RoundedCornerShape(radius.dp), color = bg, contentColor = content, interactionSource = source,
        border = if (focused) BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface) else null,
        modifier = modifier.height(56.dp).graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Row(Modifier.padding(horizontal = if (radius > 20) 22.dp else 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
            Text(label, fontFamily = GoogleSans, fontSize = 16.sp, fontWeight = FontWeight(600), modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) = Text(
    text, fontFamily = GoogleSans, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight(600),
    modifier = modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 10.dp),
)

/** Álbum que falta en la tele: portada en gris (a color si aún no ha salido), enfocable; OK abre su ficha. */
@Composable
private fun TvMissing(g: dev.jotnar.skald.data.music.ReleaseGroup, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.width(128.dp).clickable(interactionSource = source, indication = null, onClick = onClick)) {
        dev.jotnar.skald.ui.rd.MissingCover(g.coverUrl, Modifier.size(128.dp).focusFrame(source, shape), shape, dim = !g.upcoming)
        Text(g.title, fontFamily = GoogleSans, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight(550), maxLines = 1,
            overflow = TextOverflow.Ellipsis, color = if (g.upcoming) c.onSurface else c.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
        Text(dev.jotnar.skald.ui.rd.releaseSubtitle(g).let { if (g.upcoming) str(R.string.upcoming, it) else it }, fontFamily = GoogleSans, fontSize = 12.sp,
            lineHeight = 16.sp, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Ficha de un álbum que falta (tele): portada grande, título, fecha y tipo; MusicBrainz si hay navegador. */
@Composable
private fun TvReleaseDialog(g: dev.jotnar.skald.data.music.ReleaseGroup, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val intent = remember(g.id) { android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(g.musicbrainzUrl)) }
    val canOpen = remember(g.id) { intent.resolveActivity(context.packageManager) != null }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                dev.jotnar.skald.ui.rd.MissingCover(g.bigCoverUrl ?: g.coverUrl, Modifier.size(180.dp), RoundedCornerShape(20.dp), dim = false)
                Column {
                    Text(g.title, fontFamily = GoogleSans, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight(700), maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(dev.jotnar.skald.ui.rd.prettyDate(g.date.ifBlank { g.year }).ifBlank { null }, g.kindLabel).joinToString(" · "),
                        fontFamily = GoogleSans, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                    Text(if (g.upcoming) str(R.string.not_out_yet) else str(R.string.not_in_your_library), fontFamily = GoogleSans, fontSize = 14.sp, fontWeight = FontWeight(600),
                        color = if (g.upcoming) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
                }
            }
        },
        confirmButton = {
            if (canOpen) androidx.compose.material3.TextButton(onClick = { suspendRunCatching { context.startActivity(intent) }; onDismiss() }) { Text(str(R.string.open_on_musicbrainz)) }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text(str(R.string.close)) } },
    )
}
