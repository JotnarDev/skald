package dev.jotnar.skald.debug

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.jotnar.skald.data.books.Bookmark
import dev.jotnar.skald.data.books.Chapter
import dev.jotnar.skald.data.history.PositionMark
import dev.jotnar.skald.data.settings.Sound
import dev.jotnar.skald.ui.player.BookmarksSheet
import dev.jotnar.skald.ui.player.SpeedSoundSheet
import dev.jotnar.skald.ui.theme.SkaldTheme
import dev.jotnar.skald.ui.theme.SpokenTheme

/**
 * Solo debug: enseña una hoja con datos inventados para revisarla en el emulador sin reproducir nada.
 * `adb shell am start -n dev.jotnar.skald/.debug.SheetsPreviewActivity --es sheet speed|bookmarks|history`
 */
class SheetsPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val which = intent.getStringExtra("sheet") ?: "speed"
        val day = 86_400_000L
        val now = System.currentTimeMillis()
        val chapters = List(24) { Chapter(it, it * 1200.0, (it + 1) * 1200.0, "Chapter title ${it + 1}") }
        setContent {
            SkaldTheme(dark = true) {
                SpokenTheme(podcast = false) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                        Box(Modifier.fillMaxSize())
                        var sound by remember { mutableStateOf(Sound(1.25f, ownSpeed = true, silence = true, boost = false)) }
                        when (which) {
                            "speed" -> SpeedSoundSheet(
                                "The Salt Road", false, sound, 1f, 11 * 3600.0,
                                onSpeed = { v, _ -> sound = sound.copy(speed = v) }, onSilence = { sound = sound.copy(silence = it) },
                                onBoost = { sound = sound.copy(boost = it) }, onDismiss = { finish() },
                            )
                            else -> BookmarksSheet(
                                "The Salt Road", chapters, 15758.0,
                                bookmarks = listOf(
                                    Bookmark(1089.0, "Names of the three brothers", now - 8 * day),
                                    Bookmark(4360.0, "Chapter title 4", now - 7 * day),
                                    Bookmark(9675.0, "Quote: “salt keeps what water forgets”", now - 3 * day),
                                    Bookmark(14282.0, "The map was drawn by her father all along", now - day),
                                ),
                                bookmarksError = null, loading = false,
                                history = listOf(
                                    PositionMark(14751.0, PositionMark.Kind.Sleep, now - 10 * 3600_000L),
                                    PositionMark(14480.0, PositionMark.Kind.Jump, now - 11 * 3600_000L, 14400.0 + 1300),
                                    PositionMark(13442.0, PositionMark.Kind.Jump, now - day, 12000.0),
                                    PositionMark(12617.0, PositionMark.Kind.Pause, now - day - 3600_000L),
                                ),
                                onJump = {}, onAdd = {}, onRename = { _, _ -> }, onDelete = {}, onDismiss = { finish() },
                            )
                        }
                    }
                }
            }
        }
    }
}
