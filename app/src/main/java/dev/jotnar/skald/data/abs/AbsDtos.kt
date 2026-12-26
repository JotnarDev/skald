package dev.jotnar.skald.data.abs

import kotlinx.serialization.Serializable

// Solo los campos que usa la app (Json { ignoreUnknownKeys = true }).

@Serializable data class ALibraries(val libraries: List<ALibrary> = emptyList())
@Serializable data class ALibrary(val id: String, val name: String = "", val mediaType: String = "book", val displayOrder: Int = 0)

@Serializable data class AItemsPage(val results: List<AItem> = emptyList(), val total: Int = 0)
@Serializable data class AInProgress(val libraryItems: List<AItem> = emptyList())
@Serializable data class ASeriesPage(val results: List<ASeries> = emptyList(), val total: Int = 0)
/** Una serie con sus libros, ya en orden de número. */
@Serializable data class ASeries(val id: String, val name: String = "", val books: List<ASeriesBook> = emptyList())
@Serializable data class ASeriesBook(val id: String)

@Serializable data class AItem(
    val id: String,
    val libraryId: String = "",
    val mediaType: String = "book",
    val addedAt: Long = 0,
    val media: AMedia = AMedia(),
    val recentEpisode: AEpisode? = null,
)
@Serializable data class AMedia(
    val metadata: AMetadata = AMetadata(),
    val coverPath: String? = null,
    val duration: Double = 0.0,
    val size: Long = 0,
    val numChapters: Int = 0,
    val numEpisodes: Int = 0,
    val chapters: List<AChapter> = emptyList(),
    val episodes: List<AEpisode> = emptyList(),
    /** Solo en la ficha expandida de un libro: sus archivos de audio, como en una sesión. */
    val tracks: List<ATrack> = emptyList(),
)
@Serializable data class AMetadata(
    val title: String? = null,
    val subtitle: String? = null,
    val authorName: String? = null,
    val author: String? = null,
    val narratorName: String? = null,
    val seriesName: String? = null,
    val publishedYear: String? = null,
    val description: String? = null,
    val descriptionPlain: String? = null,
)
@Serializable data class AChapter(val id: Int = 0, val start: Double = 0.0, val end: Double = 0.0, val title: String = "")
@Serializable data class AEpisode(
    val id: String,
    val libraryItemId: String = "",
    val title: String = "",
    val description: String? = null,
    val pubDate: String? = null,
    val publishedAt: Long? = null,
    val duration: Double? = null,
    val season: String? = null,
    val episode: String? = null,
    val audioTrack: ATrack? = null,
    val audioFile: AAudioFile? = null,
)
@Serializable data class AAudioFile(val duration: Double? = null)
/** Estante de /personalized: "continue-listening", "newest-episodes", "recently-added"… */
@Serializable data class AShelf(val id: String, val type: String = "", val entities: List<kotlinx.serialization.json.JsonElement> = emptyList())
@Serializable data class AProgressPatch(val currentTime: Double, val duration: Double, val progress: Double, val isFinished: Boolean = false)
@Serializable data class ATrack(
    val index: Int = 0,
    val startOffset: Double = 0.0,
    val duration: Double = 0.0,
    val contentUrl: String = "",
    val mimeType: String? = null,
    val title: String? = null,
)

@Serializable data class AMe(val mediaProgress: List<AProgress> = emptyList(), val bookmarks: List<ABookmark> = emptyList())
@Serializable data class ABookmark(val libraryItemId: String = "", val title: String = "", val time: Double = 0.0, val createdAt: Long = 0)
@Serializable data class AProgress(
    val libraryItemId: String = "",
    val episodeId: String? = null,
    val duration: Double = 0.0,
    val progress: Double = 0.0,
    val currentTime: Double = 0.0,
    val isFinished: Boolean = false,
    val lastUpdate: Long = 0,
)

@Serializable data class ASession(
    val id: String,
    val libraryItemId: String = "",
    val episodeId: String? = null,
    val mediaType: String = "book",
    val displayTitle: String? = null,
    val displayAuthor: String? = null,
    val duration: Double = 0.0,
    val currentTime: Double = 0.0,
    val chapters: List<AChapter> = emptyList(),
    val audioTracks: List<ATrack> = emptyList(),
)

@Serializable data class APlayRequest(
    val deviceInfo: ADeviceInfo,
    val forceDirectPlay: Boolean = true,
    val forceTranscode: Boolean = false,
    val supportedMimeTypes: List<String>,
    val mediaPlayer: String = "Media3",
)
@Serializable data class ADeviceInfo(
    val deviceId: String,
    val clientName: String = "Skald",
    val clientVersion: String,
    val manufacturer: String,
    val model: String,
    val sdkVersion: Int,
)
@Serializable data class ASyncRequest(val currentTime: Double, val timeListened: Double, val duration: Double)

@Serializable data class AListeningSessions(val sessions: List<AListeningSession> = emptyList(), val numPages: Int = 1)

/** Una sesión de escucha: [timeListening] en segundos, [updatedAt] en milisegundos. */
@Serializable data class AListeningSession(
    val libraryItemId: String? = null,
    val episodeId: String? = null,
    val mediaType: String? = null,
    val displayTitle: String? = null,
    val displayAuthor: String? = null,
    val timeListening: Double = 0.0,
    val startedAt: Long = 0,
    val updatedAt: Long = 0,
    val duration: Double = 0.0,
    val currentTime: Double = 0.0,
)
