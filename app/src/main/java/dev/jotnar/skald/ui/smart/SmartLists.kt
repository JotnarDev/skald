package dev.jotnar.skald.ui.smart

import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import dev.jotnar.skald.l10n.plural
import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.core.suspendRunCatching
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dev.jotnar.skald.data.music.MusicRepository
import dev.jotnar.skald.data.music.SongMeta
import dev.jotnar.skald.data.music.Track
import dev.jotnar.skald.data.smart.Smart
import dev.jotnar.skald.data.smart.SmartList
import dev.jotnar.skald.data.smart.SmartListStore
import dev.jotnar.skald.data.smart.SmartRule
import dev.jotnar.skald.data.smart.SmartSort
import dev.jotnar.skald.ui.components.entrance
import dev.jotnar.skald.ui.components.rise
import dev.jotnar.skald.ui.music.CenteredLoading
import dev.jotnar.skald.ui.music.ErrorMessage
import dev.jotnar.skald.ui.music.Loadable
import dev.jotnar.skald.ui.music.TrackRow
import dev.jotnar.skald.ui.music.formatLong
import dev.jotnar.skald.ui.player.LocalPlayer
import dev.jotnar.skald.ui.player.graph
import dev.jotnar.skald.ui.playlists.songs
import kotlinx.coroutines.launch

// ---------- Sección en Music › Playlists ----------

/** "Smart lists": las listas inteligentes de este teléfono, encima de las del servidor. */
fun LazyListScope.smartListsSection(lists: List<SmartList>, onOpen: (String) -> Unit, onNew: () -> Unit) {
    item(key = "smart-head") {
        Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(str(R.string.smart_lists), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            TextButton(onClick = onNew) { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(str(R.string.new_smart_list)) }
        }
    }
    if (lists.isEmpty()) item(key = "smart-empty") {
        Text(
            str(R.string.lists_that_fill_themselves_favourites_you),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
    }
    items(lists, key = { "smart:" + it.id }) { l ->
        ListItem(
            modifier = Modifier.clickable { onOpen(l.id) },
            leadingContent = { SmartTile(Modifier.size(56.dp), 14.dp) },
            supportingContent = { Text(summary(l), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        ) { Text(l.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

fun summary(l: SmartList) = (l.rules.map(Smart::describe).ifEmpty { listOf(str(R.string.all_songs)) } + l.sort.label).joinToString(" · ")

@Composable
fun SmartTile(modifier: Modifier, corner: androidx.compose.ui.unit.Dp, iconSize: androidx.compose.ui.unit.Dp = 26.dp) {
    val c = MaterialTheme.colorScheme
    Box(modifier.clip(RoundedCornerShape(corner)).background(c.tertiaryContainer), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.AutoAwesome, null, tint = c.onTertiaryContainer, modifier = Modifier.size(iconSize))
    }
}

/** "New smart list": puntos de partida o en blanco. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewSmartSheet(onDismiss: () -> Unit, onPick: (SmartList) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(str(R.string.new_smart_list), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 24.dp, bottom = 4.dp))
        Text(str(R.string.start_from_one_of_these_and), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp))
        Smart.starters.forEach { s ->
            ListItem(
                modifier = Modifier.clickable { onPick(s.copy(id = java.util.UUID.randomUUID().toString())) },
                leadingContent = { SmartTile(Modifier.size(44.dp), 12.dp, 22.dp) },
                supportingContent = { Text(summary(s), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            ) { Text(s.name) }
        }
        ListItem(
            modifier = Modifier.clickable { onPick(SmartList(name = "", rules = emptyList())) },
            leadingContent = { Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, null) } },
            supportingContent = { Text(str(R.string.pick_your_own_rules)) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        ) { Text(str(R.string.blank)) }
        Spacer(Modifier.height(24.dp))
    }
}

// ---------- Lista ----------

class SmartListViewModel(
    private val repo: MusicRepository, private val store: SmartListStore, val id: String, private val preset: SmartList? = null,
    /** Canciones que no salen de reglas (los mixes de Inicio); `fresh` pide el índice de nuevo. */
    private val fixed: (suspend (fresh: Boolean) -> List<Track>)? = null,
    /** En lugar del resumen de las reglas. */
    val subtitle: String? = null,
) : ViewModel() {
    /** Lista fija de la pestaña Música del teléfono (Songs, Most played…): no se edita ni se borra. */
    val isPreset get() = preset != null
    var list by mutableStateOf(preset ?: store.get(id))
        private set
    var state by mutableStateOf<Loadable<List<Track>>>(Loadable.Loading)
        private set

    init {
        if (preset != null) load() else viewModelScope.launch {
            store.state.collect { s ->
                val l = s.lists.firstOrNull { it.id == id }
                if (l != list || state is Loadable.Loading) { list = l; load() }
            }
        }
    }

    fun load(fresh: Boolean = false) = viewModelScope.launch {
        val l = list ?: return@launch
        if (state !is Loadable.Ready) state = Loadable.Loading
        state = suspendRunCatching { Loadable.Ready(fixed?.invoke(fresh) ?: Smart.evaluate(l, repo.songIndex(if (fresh) 0 else 10 * 60_000L))) }
            .getOrElse { Loadable.Failed(str(R.string.couldnt_read_your_library)) }
    }

    fun delete() = store.delete(id)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartListScreen(
    vm: SmartListViewModel, onBack: () -> Unit, onEdit: (SmartList) -> Unit, onAlbum: (String) -> Unit, onArtist: (String) -> Unit, bottomBar: @Composable () -> Unit,
    /** Cabecera en lugar del icono de lista inteligente (los géneros dibujan su tarjeta). */
    header: (@Composable (Modifier) -> Unit)? = null,
) {
    val l = vm.list
    LaunchedEffect(l == null) { if (l == null) onBack() }
    if (l == null) return
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val player = LocalPlayer.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = str(R.string.back)) } },
                actions = {
                    IconButton(onClick = { vm.load(fresh = true) }) { Icon(Icons.Rounded.Refresh, contentDescription = str(R.string.refresh)) }
                    if (!vm.isPreset) Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = str(R.string.smart_list_options)) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text(str(R.string.edit_rules)) }, leadingIcon = { Icon(Icons.Rounded.Tune, null) }, onClick = { menu = false; onEdit(l) })
                            DropdownMenuItem(text = { Text(str(R.string.delete_smart_list)) }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = { menu = false; confirmDelete = true })
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
        bottomBar = bottomBar,
    ) { padding ->
        val m = MaterialTheme.motionScheme
        val px = with(LocalDensity.current) { 24.dp.toPx() }
        val head = entrance(0, m.slowSpatialSpec())
        val rest = entrance(120, m.defaultSpatialSpec())
        val tracks = (vm.state as? Loadable.Ready)?.value
        LazyColumn(contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp), modifier = Modifier.fillMaxSize()) {
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (header != null) header(Modifier.widthIn(max = 360.dp).fillMaxWidth().rise(head.value, px))
                    else SmartTile(Modifier.size(180.dp).rise(head.value, px), 32.dp, 72.dp)
                    Spacer(Modifier.height(20.dp))
                    Text(l.name, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, modifier = Modifier.rise(rest.value, px))
                    Text(vm.subtitle ?: summary(l), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp).rise(rest.value, px))
                    if (tracks != null) Text(
                        listOfNotNull(songs(tracks.size), formatLong((tracks.sumOf { it.durationMs } / 1000).toInt()).takeIf { tracks.isNotEmpty() }).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp),
                    )
                    Row(Modifier.padding(vertical = 20.dp).rise(rest.value, px), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = { tracks?.let { player.play(it) } }, enabled = !tracks.isNullOrEmpty(), modifier = Modifier.height(52.dp).widthIn(min = 150.dp)) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null); Spacer(Modifier.width(8.dp)); Text(str(R.string.play))
                        }
                        FilledTonalButton(onClick = { tracks?.let { player.play(it, shuffled = true) } }, enabled = !tracks.isNullOrEmpty(), modifier = Modifier.height(52.dp).widthIn(min = 150.dp)) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null); Spacer(Modifier.width(8.dp)); Text(str(R.string.shuffle))
                        }
                    }
                }
            }
            when (val s = vm.state) {
                Loadable.Loading -> item {
                    Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Text(str(R.string.reading_your_library), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))
                    }
                }
                is Loadable.Failed -> item { ErrorMessage(s.message, { vm.load(fresh = true) }) }
                is Loadable.Ready -> {
                    if (s.value.isEmpty()) item {
                        Text(str(R.string.no_songs_match_these_rules_yet), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth().padding(24.dp))
                    }
                    itemsIndexed(s.value, key = { _, t -> t.id }) { i, t ->
                        TrackRow(t, playing = player.current?.id == t.id, isPlayingNow = player.isPlaying, showCover = true,
                            onClick = { player.play(s.value, i) }, onAlbum = onAlbum, onArtist = onArtist)
                    }
                }
            }
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text(str(R.string.delete_3, l.name)) },
        text = { Text(str(R.string.only_the_rules_are_deleted_your)) },
        confirmButton = { TextButton(onClick = { confirmDelete = false; vm.delete() }) { Text(str(R.string.delete)) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(str(R.string.cancel)) } },
    )
}

// ---------- Editor ----------

private val ruleKinds: List<Pair<String, SmartRule>> get() = listOf(
    str(R.string.favourite) to SmartRule.Favourite(),
    str(R.string.rating) to SmartRule.RatingAtLeast(4),
    str(R.string.not_rated) to SmartRule.Unrated,
    str(R.string.year) to SmartRule.Years(1990, 1999),
    str(R.string.genre_2) to SmartRule.Genre(),
    str(R.string.artist_2) to SmartRule.Artist(),
    str(R.string.played_at_least) to SmartRule.PlaysAtLeast(5),
    str(R.string.played_at_most) to SmartRule.PlaysAtMost(0),
    str(R.string.played_recently) to SmartRule.PlayedWithin(30),
    str(R.string.not_played_for_2) to SmartRule.NotPlayedFor(90),
    str(R.string.added_recently) to SmartRule.AddedWithin(30),
)

private val periods = listOf(7, 30, 90, 180, 365, 730)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SmartEditScreen(initial: SmartList, isNew: Boolean, onClose: () -> Unit, onSaved: (String) -> Unit) {
    val context = LocalContext.current
    val graph = context.graph
    var name by remember { mutableStateOf(initial.name) }
    var rules by remember { mutableStateOf(initial.rules) }
    var sort by remember { mutableStateOf(initial.sort) }
    var limit by remember { mutableStateOf(initial.limit) }
    var editing by remember { mutableStateOf<Pair<Int, SmartRule>?>(null) }
    var adding by remember { mutableStateOf(false) }
    var index by remember { mutableStateOf<List<SongMeta>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { suspendRunCatching { graph.music.songIndex() }.onSuccess { index = it }.onFailure { failed = true } }
    val draft = SmartList(initial.id, name.trim(), rules, sort, limit)
    val count = index?.let { songs -> remember(songs, rules) { val now = System.currentTimeMillis(); songs.count { s -> rules.all { Smart.matches(it, s, now) } } } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isNew) str(R.string.new_smart_list) else str(R.string.edit_smart_list)) },
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = str(R.string.cancel)) } },
                actions = {
                    TextButton(onClick = { graph.smart.save(draft); onSaved(draft.id) }, enabled = draft.name.isNotEmpty()) { Text(str(R.string.save)) }
                },
            )
        },
    ) { padding ->
        LazyColumn(contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 32.dp), modifier = Modifier.fillMaxSize()) {
            item {
                OutlinedTextField(name, { name = it }, label = { Text(str(R.string.name)) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp))
                Label(str(R.string.songs_that_match_all_of_these))
            }
            if (rules.isEmpty()) item {
                Text(str(R.string.no_rules_every_song_on_your), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
            }
            itemsIndexed(rules) { i, r ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(16.dp))
                        .clickable(enabled = r != SmartRule.Unrated) { editing = i to r },
                ) {
                    Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(Smart.describe(r), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        IconButton(onClick = { rules = rules.filterIndexed { j, _ -> j != i } }) { Icon(Icons.Rounded.Close, contentDescription = str(R.string.remove_rule)) }
                    }
                }
            }
            item {
                Box(Modifier.padding(horizontal = 12.dp)) {
                    TextButton(onClick = { adding = true }) { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(str(R.string.add_rule)) }
                    DropdownMenu(expanded = adding, onDismissRequest = { adding = false }) {
                        ruleKinds.forEach { (label, r) ->
                            DropdownMenuItem(text = { Text(label) }, onClick = {
                                adding = false
                                if (r == SmartRule.Unrated) rules = rules + r else editing = -1 to r
                            })
                        }
                    }
                }
                Label(str(R.string.order))
                FlowRow(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmartSort.entries.forEach { s -> FilterChip(selected = sort == s, onClick = { sort = s }, label = { Text(s.label) }) }
                }
                Label(str(R.string.how_many))
                FlowRow(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(25, 50, 100, 250, null).forEach { n ->
                        FilterChip(selected = limit == n, onClick = { limit = n }, label = { Text(n?.let { plural(R.plurals.songs, it) } ?: str(R.string.no_limit)) })
                    }
                }
                Text(
                    when {
                        failed -> str(R.string.couldnt_read_your_library_to_count)
                        count == null -> str(R.string.counting_songs)
                        else -> "${songs(count)} match" + if (limit != null && count > limit!!) str(R.string.the_list_keeps, limit) else ""
                    },
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp),
                )
            }
        }
    }
    editing?.let { (i, r) ->
        RuleDialog(r, genres = index?.mapNotNull { it.genre }?.distinct()?.sorted().orEmpty(), onDismiss = { editing = null }) { new ->
            rules = if (i < 0) rules + new else rules.mapIndexed { j, old -> if (j == i) new else old }
            editing = null
        }
    }
}

@Composable
private fun Label(text: String) = Text(
    text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuleDialog(rule: SmartRule, genres: List<String>, onDismiss: () -> Unit, onDone: (SmartRule) -> Unit) {
    var r by remember { mutableStateOf(rule) }
    fun numberField(value: String, label: String, onChange: (String) -> Unit) = @Composable {
        OutlinedTextField(value, { v -> onChange(v.filter(Char::isDigit).take(5)) }, label = { Text(label) }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(ruleKinds.firstOrNull { it.second::class == rule::class }?.first ?: str(R.string.rule)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (val x = r) {
                    is SmartRule.Favourite -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(x.on, { r = SmartRule.Favourite(true) }, label = { Text(str(R.string.favourite)) })
                        FilterChip(!x.on, { r = SmartRule.Favourite(false) }, label = { Text(str(R.string.not_a_favourite)) })
                    }
                    is SmartRule.RatingAtLeast -> {
                        Text(str(R.string.at_least))
                        Stars(x.stars) { r = SmartRule.RatingAtLeast(it.coerceAtLeast(1)) }
                    }
                    is SmartRule.Years -> {
                        var from by remember { mutableStateOf(x.from?.toString().orEmpty()) }
                        var to by remember { mutableStateOf(x.to?.toString().orEmpty()) }
                        numberField(from, str(R.string.from_year)) { from = it; r = SmartRule.Years(it.toIntOrNull(), to.toIntOrNull()) }()
                        numberField(to, str(R.string.to_year)) { to = it; r = SmartRule.Years(from.toIntOrNull(), it.toIntOrNull()) }()
                    }
                    is SmartRule.Genre -> if (genres.isEmpty()) Text(str(R.string.your_songs_have_no_genres_yet)) else
                        FlowRow(Modifier.heightIn(max = 360.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            genres.forEach { g ->
                                val on = g in x.names
                                FilterChip(on, { r = SmartRule.Genre(if (on) x.names - g else x.names + g) }, label = { Text(g) })
                            }
                        }
                    is SmartRule.Artist -> OutlinedTextField(x.name, { r = SmartRule.Artist(it) }, label = { Text(str(R.string.artist_name_contains)) }, singleLine = true)
                    is SmartRule.PlaysAtLeast -> numberField(if (x.n == 0L) "" else x.n.toString(), str(R.string.times_played)) { r = SmartRule.PlaysAtLeast(it.toLongOrNull() ?: 0) }()
                    is SmartRule.PlaysAtMost -> numberField(x.n.toString(), str(R.string.times_played_0_never)) { r = SmartRule.PlaysAtMost(it.toLongOrNull() ?: 0) }()
                    is SmartRule.PlayedWithin -> Periods(x.days) { r = SmartRule.PlayedWithin(it) }
                    is SmartRule.NotPlayedFor -> Periods(x.days) { r = SmartRule.NotPlayedFor(it) }
                    is SmartRule.AddedWithin -> Periods(x.days) { r = SmartRule.AddedWithin(it) }
                    SmartRule.Unrated -> Text(str(R.string.songs_without_stars))
                }
                Text(Smart.describe(r), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
        },
        confirmButton = {
            TextButton(onClick = { onDone(r) }, enabled = (r as? SmartRule.Years)?.let { it.from != null || it.to != null } ?: true) { Text(str(R.string.done)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str(R.string.cancel)) } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Periods(days: Int, onPick: (Int) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    periods.forEach { d -> FilterChip(days == d, { onPick(d) }, label = { Text(Smart.days(d).replaceFirstChar { it.uppercase() }.let { if (it.first().isDigit()) it else "1 $it" }) }) }
}

// ---------- Estrellas ----------

/** Fila de 5 estrellas: tocar una pone esa valoración. */
@Composable
fun Stars(value: Int, onChange: (Int) -> Unit) = Row {
    for (n in 1..5) IconButton(onClick = { onChange(n) }, modifier = Modifier.semantics { selected = n == value }) {
        Icon(
            if (n <= value) Icons.Rounded.Star else Icons.Rounded.StarBorder,
            contentDescription = plural(R.plurals.stars, n),
            tint = if (n <= value) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

fun starsLabel(n: Int) = if (n <= 0) str(R.string.not_rated) else "★".repeat(n) + "☆".repeat(5 - n)

/** "Rate": se guarda en el servidor al tocar Done (solo canciones del servidor). */
@Composable
fun RateDialog(title: String, current: Int, onDismiss: () -> Unit, onRate: (Int) -> Unit) {
    var v by remember { mutableIntStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str(R.string.rate_4, title), maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column {
                Stars(v) { v = if (it == v) 0 else it }
                Text(if (v == 0) str(R.string.not_rated) else str(R.string.tap_the_same_star_again_to), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 12.dp, top = 4.dp))
            }
        },
        confirmButton = { TextButton(onClick = { onRate(v) }, enabled = v != current) { Text(str(R.string.done)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str(R.string.cancel)) } },
    )
}
