package dev.jotnar.skald.ui.music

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
import androidx.compose.foundation.lazy.LazyColumn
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
        if (vm.starError) { Toast.makeText(context, "Couldn't save the favourite", Toast.LENGTH_SHORT).show(); vm.starError = false }
    }
    CoverTheme(detail?.image, dark = true) {
        val c = MaterialTheme.colorScheme
        Scaffold(containerColor = c.surface, contentColor = c.onSurface, bottomBar = bottomBar) { padding ->
            val list = rememberLazyListState()
            val slot = remember { NameSlot() }
            var logoFailed by remember(vm.logo) { mutableStateOf(false) }
            val logo = vm.logo?.takeIf { !logoFailed }
            var rootTop by remember { mutableFloatStateOf(0f) }
            Box(Modifier.fillMaxSize().onGloballyPositioned { rootTop = it.positionInWindow().y }) {
                when (val s = vm.state) {
                    Loadable.Loading -> CenteredLoading()
                    is Loadable.Failed -> ErrorMessage(s.message, vm::load)
                    is Loadable.Ready -> ArtistContent(vm, s.value, padding, list, onAlbum, onArtist) {
                        // Hueco invisible del nombre: mide su sitio para el logo que viaja.
                        ArtistName(s.value.artist.name, logo, { logoFailed = true }, Modifier.graphicsLayer { alpha = 0f }.onGloballyPositioned {
                            slot.top = it.positionInWindow().y - rootTop
                            slot.height = it.size.height.toFloat()
                        })
                    }
                }
                // Barra superior: fija, con una sombra suave para que se lea sobre fotos claras.
                Box(Modifier.fillMaxWidth().height(120.dp).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent))))
                // Al pasar la foto, la barra toma el color del fondo para no quedar encima de la lista.
                val heroPx = with(LocalDensity.current) { 300.dp.toPx() }
                val solid by remember { androidx.compose.runtime.derivedStateOf { if (list.firstVisibleItemIndex > 0) 1f else (list.firstVisibleItemScrollOffset / heroPx).coerceIn(0f, 1f) } }
                Box(Modifier.fillMaxWidth().graphicsLayer { alpha = solid }.background(c.surface).statusBarsPadding().height(64.dp))
                if (detail != null) CollapsingName(detail.artist.name, logo, { logoFailed = true }, slot, list)
                Row(Modifier.statusBarsPadding().height(64.dp).fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White) }
                    Spacer(Modifier.weight(1f))
                    if (detail != null && vm.canStar) {
                        val scale by animateFloatAsState(if (vm.starred) 1f else 0.9f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "heart")
                        IconButton(onClick = vm::toggleStar) {
                            Icon(
                                if (vm.starred) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = if (vm.starred) "Remove from favourites" else "Add to favourites",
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
        IconButton(onClick = { open = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "More", tint = Color.White) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Play top songs next") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) },
                enabled = d.topTracks.isNotEmpty(), onClick = { open = false; player.playNext(d.topTracks) },
            )
            DropdownMenuItem(
                text = { Text("Add all songs to queue") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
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
                            if (d.albums.size == 1) "1 album" else "${d.albums.size} albums",
                            songs.takeIf { it > 0 }?.let { if (it == 1) "1 song" else "$it songs" },
                        ).joinToString(" · "),
                        fontFamily = GoogleSans, fontSize = 14.sp, lineHeight = 20.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
        item(key = "actions") {
            Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp).rise(parts[1].value, px), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeroButton(Icons.Rounded.PlayArrow, "Play", c.primary, c.onPrimary, 28) {
                    // Sin canciones populares (artistas pequeños o del teléfono): todas, álbum por álbum.
                    if (d.topTracks.isNotEmpty()) player.play(d.topTracks) else scope.launch { player.play(vm.allTracks(d)) }
                }
                HeroButton(Icons.Rounded.Shuffle, "Shuffle", c.secondaryContainer, c.onSecondaryContainer, 16) {
                    scope.launch { player.play(vm.allTracks(d), shuffled = true) }
                }
                if (canMix(d.artist.id)) {
                    val startMix = rememberStartMix()
                    HeroButton(Icons.Rounded.Radio, "Mix", c.secondaryContainer, c.onSecondaryContainer, 16) {
                        startMix(MixSeed(d.artist.id, d.artist.name, d.artist.name))
                    }
                }
            }
        }
        if (d.topTracks.isNotEmpty()) {
            item(key = "topTitle") { SectionTitle("Top songs", Modifier.rise(parts[2].value, px)) }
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
                    SectionTitle("Albums")
                    CoverFlow(d.albums, onAlbum, Modifier.padding(top = 4.dp))
                }
            }
        }
        if (d.similar.isNotEmpty()) {
            item(key = "similar") {
                Column(Modifier.rise(parts[4].value, px)) {
                    SectionTitle("Similar artists")
                    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(d.similar, key = { "sim" + it.id }) { a ->
                            Column(Modifier.width(96.dp).clickable { onArtist(a.id) }, horizontalAlignment = Alignment.CenterHorizontally) {
                                Cover(a.cover, Modifier.size(96.dp), CircleShape, Icons.Rounded.Person)
                                Text(a.name, fontFamily = GoogleSans, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight(550), maxLines = 2,
                                    textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                            }
                        }
                    }
                }
            }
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
private fun HeroButton(icon: ImageVector, label: String, container: Color, content: Color, radius: Int, enabled: Boolean = true, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val scale by pressScale(source)
    val bg by animateColorAsState(if (enabled) container else container.copy(alpha = 0.4f), label = "btn")
    Surface(
        onClick = onClick, enabled = enabled, shape = RoundedCornerShape(radius.dp), color = bg, contentColor = content, interactionSource = source,
        modifier = Modifier.height(56.dp).graphicsLayer { scaleX = scale; scaleY = scale },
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
