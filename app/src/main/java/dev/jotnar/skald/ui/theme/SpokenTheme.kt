package dev.jotnar.skald.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

/**
 * Audiolibros en ámbar y podcasts en verde azulado (los colores de la marca para cada tipo):
 * el color principal del tema pasa a ser el del tipo de contenido.
 */
@Composable
fun SpokenTheme(podcast: Boolean, content: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme
    val x = LocalSkaldColors.current
    val scheme = if (podcast) c.copy(
        primary = x.podcast, onPrimary = x.onPodcast,
        primaryContainer = x.podcastContainer, onPrimaryContainer = x.onPodcastContainer,
    ) else c.copy(
        primary = c.tertiary, onPrimary = c.onTertiary,
        primaryContainer = c.tertiaryContainer, onPrimaryContainer = c.onTertiaryContainer,
    )
    MaterialTheme(colorScheme = scheme, content = content)
}
