package dev.jotnar.skald

import android.content.ComponentName
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.media3.session.legacy.MediaBrowserCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.jotnar.skald.data.settings.CarView
import dev.jotnar.skald.playback.PlaybackService
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Se conecta al servicio como lo hace Android Auto (MediaBrowser del sistema, la API "legacy")
 * y recorre el catálogo. Pensado para el emulador con los servidores falsos conectados.
 */
@android.annotation.SuppressLint("RestrictedApi")
@RunWith(AndroidJUnit4::class)
class AndroidAutoTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val main = Handler(Looper.getMainLooper())
    private lateinit var browser: MediaBrowser
    private lateinit var controller: MediaController

    @Before fun connect() {
        val done = CountDownLatch(1)
        main.post {
            browser = MediaBrowser(context, ComponentName(context, PlaybackService::class.java), object : MediaBrowser.ConnectionCallback() {
                override fun onConnected() { done.countDown() }
            }, null)
            browser.connect()
        }
        assertTrue("connected", done.await(15, TimeUnit.SECONDS))
        controller = MediaController(context, browser.sessionToken)
    }

    @After fun disconnect() { main.post { controller.transportControls.pause(); browser.disconnect() } }

    private fun children(id: String): List<MediaBrowser.MediaItem> {
        val latch = CountDownLatch(1)
        var out: List<MediaBrowser.MediaItem> = emptyList()
        main.post {
            browser.subscribe(id, object : MediaBrowser.SubscriptionCallback() {
                override fun onChildrenLoaded(parentId: String, children: MutableList<MediaBrowser.MediaItem>) { out = children; latch.countDown(); browser.unsubscribe(id) }
                override fun onError(parentId: String) { latch.countDown() }
            })
        }
        assertTrue("children of $id", latch.await(20, TimeUnit.SECONDS))
        return out
    }

    private fun waitPlaying(): String {
        val end = System.currentTimeMillis() + 20_000
        while (System.currentTimeMillis() < end) {
            if (controller.playbackState?.state == PlaybackState.STATE_PLAYING) return controller.metadata?.description?.title.toString()
            Thread.sleep(250)
        }
        throw AssertionError("not playing: ${controller.playbackState}")
    }

    @Test fun rootHasFourTabsAndSearch() {
        assertTrue(browser.extras?.getBoolean("android.media.browse.SEARCH_SUPPORTED") == true)
        val tabs = children(browser.root)
        assertEquals(listOf("Listen now", "Music", "Books", "Podcasts"), tabs.map { it.description.title.toString() })
        assertTrue(tabs.all { it.isBrowsable && it.description.iconUri != null })
    }

    @Test fun browseMusicAndPlayATrack() {
        val music = children("music")
        assertTrue(music.any { it.description.title == "Albums" })
        val albums = children("music:albums")
        assertTrue("albums", albums.isNotEmpty())
        val art = albums.first().description.iconUri
        assertNotNull(art)
        // La portada se sirve por el proveedor (firmada por la app)
        context.contentResolver.openInputStream(art!!)!!.use { assertTrue(it.read() >= 0) }
        val tracks = children(albums.first().mediaId!!)
        assertTrue(tracks.size > 1 && tracks.all { it.isPlayable })
        main.post { controller.transportControls.playFromMediaId(tracks[1].mediaId, Bundle()) }
        assertEquals(tracks[1].description.title.toString(), waitPlaying())
        assertTrue("whole album queued", (controller.queue?.size ?: 0) >= tracks.size)
    }

    @Test fun playAnAudiobookWithProgress() {
        val books = children("books")
        val book = books.first { it.mediaId!!.startsWith("book:") }
        main.post { controller.transportControls.playFromMediaId(book.mediaId, Bundle()) }
        assertEquals(book.description.title.toString(), waitPlaying())
        assertTrue("resumes from saved position", controller.playbackState!!.position >= 0)
    }

    @Test fun podcastEpisodes() {
        val pods = children("podcasts")
        val eps = children(pods.first().mediaId!!)
        assertTrue(eps.isNotEmpty() && eps.all { it.isPlayable })
    }

    @Test fun voiceSearchPlaysSomething() {
        main.post { controller.transportControls.playFromSearch("aurora", Bundle()) }
        val title = waitPlaying()
        assertTrue(title.isNotBlank())
    }

    @Test fun listenNowMixesSections() {
        val items = children("listen")
        assertTrue(items.isNotEmpty())
        val groups = items.mapNotNull { it.description.extras?.getString("android.media.browse.CONTENT_STYLE_GROUP_TITLE_HINT") }.toSet()
        assertTrue("groups: $groups", "Continue listening" in groups)
    }

    @Test fun playlistsInTheCar() {
        assertTrue(children("music").any { it.mediaId == "music:playlists" })
        val lists = children("music:playlists")
        val road = lists.first { it.description.title == "Road Trip" }
        val tracks = children(road.mediaId!!)
        assertEquals(3, tracks.size)
        main.post { controller.transportControls.playFromMediaId(tracks[2].mediaId, Bundle()) }
        assertEquals(tracks[2].description.title.toString(), waitPlaying())
        assertEquals(3, controller.queue?.size)
    }

    /** Con la copia ya guardada, las carpetas responden sin esperar al servidor (probar con uno lento). */
    @Test fun foldersAnswerWithoutWaitingForTheServer() {
        val ids = listOf("listen", "music", "music:albums", "music:artists", "music:playlists", "books", "podcasts")
        ids.forEach { id ->
            val start = System.currentTimeMillis()
            children(id)
            android.util.Log.i("SkaldCar", "primera $id ${System.currentTimeMillis() - start} ms")
        }
        ids.forEach { id ->
            val start = System.currentTimeMillis()
            assertTrue(id, children(id).isNotEmpty())
            val ms = System.currentTimeMillis() - start
            android.util.Log.i("SkaldCar", "$id $ms ms")
            assertTrue("$id: $ms ms", ms < 1_500)
        }
    }

    @Test fun chapterButtonsInABook() {
        val book = children("books").first { it.mediaId!!.startsWith("book:") }
        main.post { controller.transportControls.playFromMediaId(book.mediaId, Bundle()) }
        waitPlaying()
        fun actions() = controller.playbackState?.customActions.orEmpty().map { it.action }
        waitFor("chapter buttons, got ${actions()}") { "dev.jotnar.skald.CHAPTER_FORWARD" in actions() && "dev.jotnar.skald.CHAPTER_BACK" in actions() }
        android.util.Log.i("SkaldCar", "custom actions ${actions()}")
        fun position() = controller.playbackState!!.let { it.position + (android.os.SystemClock.elapsedRealtime() - it.lastPositionUpdateTime) }
        // La posición que ve el coche es la del capítulo.
        fun duration() = controller.metadata?.getLong(android.media.MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        fun send(a: String) = main.post { controller.transportControls.sendCustomAction("dev.jotnar.skald.$a", Bundle()) }
        main.post { controller.transportControls.seekTo(60_000) }
        waitFor("inside the chapter") { position() in 59_000L..75_000L }
        val first = duration()
        send("CHAPTER_FORWARD")
        waitFor("next chapter starts from zero") { position() < 15_000 }
        val second = duration()
        send("CHAPTER_BACK")
        waitFor("previous chapter from zero") { position() < 15_000 && duration() == first }
        android.util.Log.i("SkaldCar", "chapters: $first ms -> $second ms -> ${duration()} ms")
    }

    @Test fun theCarSeesTheChapterNotTheWholeBook() {
        val book = children("books").first { it.mediaId!!.startsWith("book:") }
        main.post { controller.transportControls.playFromMediaId(book.mediaId, Bundle()) }
        waitPlaying()
        fun duration() = controller.metadata?.getLong(android.media.MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        fun position() = controller.playbackState!!.let { it.position + (android.os.SystemClock.elapsedRealtime() - it.lastPositionUpdateTime) }
        // Ningún capítulo de la biblioteca de prueba llega a una hora; los libros enteros, sí.
        waitFor("chapter length, got ${duration()}") { duration() in 1L..3_600_000L }
        val length = duration()
        assertTrue("position ${position()} of $length", position() in 0L..length)
        main.post { controller.transportControls.seekTo(60_000) }
        waitFor("seeks inside the chapter, at ${position()}") { position() in 59_000L..75_000L }
        assertEquals(length, duration())
        main.post { controller.transportControls.sendCustomAction("dev.jotnar.skald.CHAPTER_FORWARD", Bundle()) }
        waitFor("next chapter starts from zero, at ${position()} of ${duration()}") { position() < 15_000 && duration() in 1L..3_600_000L }
        android.util.Log.i("SkaldCar", "chapter $length ms, next ${duration()} ms")
    }

    /** Lo que ve la app (un controlador de Media3): principio del archivo más posición es el punto del libro. */
    @Test fun theAppKeepsItsPlaceInTheBookAcrossChapters() {
        val book = children("books").first { it.mediaId!!.startsWith("book:") }
        main.post { controller.transportControls.playFromMediaId(book.mediaId, Bundle()) }
        waitPlaying()
        val token = androidx.media3.session.SessionToken(context, ComponentName(context, PlaybackService::class.java))
        var future: com.google.common.util.concurrent.ListenableFuture<androidx.media3.session.MediaController>? = null
        main.post { future = androidx.media3.session.MediaController.Builder(context, token).buildAsync() }
        waitFor("media3 controller") { future?.isDone == true }
        val app = future!!.get()
        fun <T> onMain(read: () -> T): T { var out: T? = null; val l = CountDownLatch(1); main.post { out = read(); l.countDown() }; l.await(5, TimeUnit.SECONDS); return out!! }
        fun global() = onMain { app.currentMediaItem!!.mediaMetadata.extras!!.getDouble(dev.jotnar.skald.playback.EXTRA_TRACK_OFFSET) + app.currentPosition / 1000.0 }
        // Los capítulos de la biblioteca de prueba duran todos lo mismo: el caso que se escapaba.
        for (sec in listOf(3600.0, 3400.0, 100.0, 5000.0)) {
            main.post { app.sendCustomCommand(dev.jotnar.skald.playback.seekBook, Bundle().apply { putDouble(dev.jotnar.skald.playback.ARG_SEC, sec) }) }
            waitFor("book at $sec, app sees ${global()}") { global() in sec - 1..sec + 10 }
            Thread.sleep(1_500)
            assertTrue("stays at $sec, app sees ${global()}", global() in sec - 1..sec + 15)
        }
        main.post { app.release() }
    }

    @Test fun musicFoldersHaveIcons() {
        val without = children("music").filter { it.description.iconUri == null }.map { it.description.title.toString() }
        assertTrue("sin icono: $without", without.isEmpty())
    }

    @Test fun musicShowsItsContentAndPlaysTheMostPlayed() {
        fun top() = children("music").filter { it.mediaId!!.startsWith("top:") }
        waitFor("most played in Music") { top().size > 1 }
        val songs = top()
        assertTrue("library folders at the end", children("music").takeLast(3).all { it.isBrowsable })
        main.post { controller.transportControls.playFromMediaId(songs[1].mediaId, Bundle()) }
        assertTrue(waitPlaying().isNotEmpty())
        waitFor("starts at the tapped song") { controller.metadata?.description?.title.toString() == songs[1].description.title.toString() }
    }

    /** Lo que lee otra app (p. ej. Material Island): botón de favorito y logo del artista. */
    @Test fun otherAppsGetTheLikeButtonAndTheArtistLogo() {
        val album = children("music:albums").first { it.description.title.toString() == "Tidewater" }
        val tracks = children(album.mediaId!!)
        main.post { controller.transportControls.playFromMediaId(tracks[0].mediaId, Bundle()) }
        waitPlaying()
        fun like() = controller.playbackState?.customActions.orEmpty().firstOrNull { it.action == "dev.jotnar.skald.LIKE" }
        waitFor("like button") { like() != null }
        val before = like()!!.icon
        main.post { controller.transportControls.sendCustomAction("dev.jotnar.skald.LIKE", Bundle()) }
        waitFor("like toggles") { like()!!.icon != before }
        fun logo() = controller.metadata?.getString("dev.jotnar.skald.ARTIST_LOGO")
        waitFor("artist logo") { logo() != null }
        val bytes = context.contentResolver.openInputStream(android.net.Uri.parse(logo()))!!.use { it.readBytes() }
        assertTrue(bytes.size > 100)
        assertNotNull("opens Skald", controller.sessionActivity)
        assertEquals(PlaybackState.STATE_PLAYING, controller.playbackState?.state)
    }

    @Test fun musicButtonsInTheCar() {
        val albums = children("music:albums")
        val tracks = children(albums.first().mediaId!!)
        main.post { controller.transportControls.playFromMediaId(tracks[0].mediaId, Bundle()) }
        waitPlaying()
        fun actions() = controller.playbackState?.customActions.orEmpty().map { it.action.removePrefix("dev.jotnar.skald.") }
        val wanted = listOf("SHUFFLE", "REPEAT", "SKIP_BACK", "SKIP_FORWARD")
        waitFor("music buttons, got ${actions()}") { actions().containsAll(wanted) }
        android.util.Log.i("SkaldCar", "custom actions ${actions()}, actions ${controller.playbackState!!.actions}")
        fun send(a: String) = main.post { controller.transportControls.sendCustomAction("dev.jotnar.skald.$a", Bundle()) }
        fun icon(a: String) = controller.playbackState!!.customActions.first { it.action.endsWith(a) }.icon
        for (a in listOf("SHUFFLE", "REPEAT")) {
            val before = icon(a)
            send(a)
            waitFor("$a changes its icon") { icon(a) != before }
        }
        fun position() = controller.playbackState!!.let { it.position + (android.os.SystemClock.elapsedRealtime() - it.lastPositionUpdateTime) }
        val start = position()
        send("SKIP_FORWARD")
        waitFor("skips forward from $start, at ${position()}") { position() > start + 20_000 }
        val there = position()
        send("SKIP_BACK")
        waitFor("skips back from $there, at ${position()}") { position() < there - 5_000 }
        assertTrue("previous and next stay", controller.playbackState!!.actions and (PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS) != 0L)
    }

    /** El panel del coche abre la dirección de la portada de lo que suena, sin credenciales. */
    @Test fun nowPlayingCoverCanBeOpenedByTheCar() {
        val tracks = children(children("music:albums").first().mediaId!!)
        main.post { controller.transportControls.playFromMediaId(tracks[0].mediaId, Bundle()) }
        waitPlaying()
        fun art() = controller.metadata?.getString(android.media.MediaMetadata.METADATA_KEY_ALBUM_ART_URI).orEmpty()
        waitFor("cover of the app, got ${art()}") { art().startsWith("content://dev.jotnar.skald.artwork/") }
        context.contentResolver.openInputStream(android.net.Uri.parse(art()))!!.use { assertTrue(it.read() >= 0) }
    }

    /** Con MediaBrowserCompat, como el coche: el MediaBrowser del sistema no recibe los avisos de cambios. */
    @Test fun listOrGridChosenInSettings() {
        val settings = (context.applicationContext as SkaldApplication).graph.settings
        val loads = java.util.concurrent.atomic.AtomicInteger()
        var last: List<MediaBrowserCompat.MediaItem> = emptyList()
        val connected = CountDownLatch(1)
        lateinit var car: MediaBrowserCompat
        main.post {
            car = MediaBrowserCompat(context, ComponentName(context, PlaybackService::class.java), object : MediaBrowserCompat.ConnectionCallback() {
                override fun onConnected() {
                    car.subscribe("music", Bundle(), object : MediaBrowserCompat.SubscriptionCallback() {
                        override fun onChildrenLoaded(parentId: String?, children: List<MediaBrowserCompat.MediaItem>?) { last = children.orEmpty(); loads.incrementAndGet() }
                        override fun onChildrenLoaded(parentId: String?, children: List<MediaBrowserCompat.MediaItem>?, options: Bundle?) = onChildrenLoaded(parentId, children)
                    })
                    connected.countDown()
                }
            }, null)
            car.connect()
        }
        assertTrue("connected", connected.await(15, TimeUnit.SECONDS))
        fun styles() = last.filter { it.isBrowsable }.map { it.description.extras?.getInt("android.media.browse.CONTENT_STYLE_PLAYABLE_HINT") }.toSet()
        try {
            waitFor("music tab") { loads.get() > 0 }
            for ((view, hint) in listOf(CarView.List to 1, CarView.Grid to 2)) {
                runBlocking { settings.setCarView(view) }
                waitFor("$view: the car is told to reload, ${styles()}") { styles() == setOf(hint) }
                assertTrue(children("music:albums").all { it.description.extras?.getInt("android.media.browse.CONTENT_STYLE_PLAYABLE_HINT") == hint })
            }
        } finally {
            main.post { car.disconnect() }
            runBlocking { settings.setCarView(CarView.Auto) }
        }
    }

    private fun waitFor(what: String, done: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!done()) {
            if (System.currentTimeMillis() > end) throw AssertionError(what)
            Thread.sleep(200)
        }
    }
}
