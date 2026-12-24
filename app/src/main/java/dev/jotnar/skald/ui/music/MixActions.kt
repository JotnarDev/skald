package dev.jotnar.skald.ui.music

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.core.suspendRunCatching
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import dev.jotnar.skald.data.music.SRV
import dev.jotnar.skald.data.music.Track
import dev.jotnar.skald.ui.player.LocalPlayer
import dev.jotnar.skald.ui.playlists.LocalMusic
import kotlinx.coroutines.launch

/** Qué origina un mix: una canción, un álbum o un artista del servidor. [first]: la canción con la que empieza (si es una canción). */
data class MixSeed(val id: String, val name: String, val artist: String?, val first: Track? = null)

/** Mix instantáneo (lienzo "Album · Mix button + song menu", aprobado). Solo música del servidor. */
fun canMix(id: String?) = id?.startsWith(SRV) == true

/** Devuelve la acción "empezar mix": pide canciones parecidas y reemplaza la cola. */
@Composable
fun rememberStartMix(): (MixSeed) -> Unit {
    val repo = LocalMusic.current
    val player = LocalPlayer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember(repo, player) {
        { seed ->
            if (repo != null) {
                Toast.makeText(context, str(R.string.starting_a_mix), Toast.LENGTH_SHORT).show()
                scope.launch {
                    val more = suspendRunCatching { repo.mix(seed.id, seed.artist, null, exclude = setOfNotNull(seed.first?.id)) }.getOrDefault(emptyList())
                    val queue = listOfNotNull(seed.first) + more
                    if (more.isEmpty()) Toast.makeText(context, str(R.string.couldnt_find_similar_songs), Toast.LENGTH_SHORT).show()
                    else player.play(queue, mix = seed.name)
                }
            }
        }
    }
}
