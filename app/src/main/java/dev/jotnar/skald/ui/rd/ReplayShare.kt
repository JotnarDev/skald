package dev.jotnar.skald.ui.rd

import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.l10n.plural
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import dev.jotnar.skald.R
import dev.jotnar.skald.core.suspendRunCatching
import dev.jotnar.skald.data.replay.Replay
import dev.jotnar.skald.data.replay.ReplaySummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Las imágenes de Replay que se comparten (1080×1920). Se dibujan en el teléfono con los colores del tema;
 * solo llevan lo que se ve: ni direcciones del servidor ni identificadores.
 */

private const val W = 1080
private const val H = 1920

/** Una pantalla de la historia. Con [art] la portada va en grande; si no, [big] va dentro de la mancha. */
data class ReplaySlide(
    val lead: String,
    val big: String,
    val unit: String,
    val line: String,
    val note: String = "",
    val art: String? = null,
    val round: Boolean = false,
    val book: Boolean = false,
    val extras: List<String> = emptyList(),
)

/** "6 hours", "1 hour" o "25 minutes". */
internal fun listened(sec: Double): Pair<String, String> {
    val minutes = (sec / 60).toInt()
    return if (minutes < 60) "$minutes" to (plural(R.plurals.minutes_word, minutes))
    else "${minutes / 60}" to (plural(R.plurals.hours_word, minutes / 60))
}

/** Radio de la mancha de borde ondulado en el ángulo [a] (radianes), como fracción del radio base. */
internal fun blobRadius(a: Float, lobes: Int = 10, depth: Float = 0.06f) = (1f + depth * cos(lobes * a)) / (1f + depth)

suspend fun shareReplay(context: Context, s: ReplaySummary, covers: Map<String, String>, colors: ColorScheme, slide: ReplaySlide? = null) {
    val uri = withContext(Dispatchers.Default) {
        val art = ReplayArt(context, colors)
        val bitmap = if (slide == null) art.summary(s, covers) else art.slide(s, slide)
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "replay").apply { mkdirs() }
            // Un nombre nuevo cada vez: la app que recibe puede guardarse la miniatura por nombre.
            dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 60 * 60_000L }?.forEach { it.delete() }
            val file = File(dir, "skald-replay-${System.currentTimeMillis()}.png")
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            FileProvider.getUriForFile(context, "${context.packageName}.share", file)
        }
    }
    val text = buildString {
        append(str(R.string.my_skald_replay_minutes_listened, s.name.replaceFirstChar { it.uppercase() }, Replay.number(s.minutes)))
        s.topArtists.firstOrNull()?.let { append(str(R.string.top_artist_2, it.name)) }
        append(".")
    }
    val send = Intent(Intent.ACTION_SEND).setType("image/png")
        .putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_TEXT, text)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(str(R.string.skald_replay_2), uri)
    context.startActivity(Intent.createChooser(send, str(R.string.share_your_replay)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
}

/** Un bloque del resumen: su alto y cómo se pinta desde una altura dada. */
private class Block(val height: Int, val draw: Canvas.(Float) -> Unit)

private class ReplayArt(private val context: Context, private val c: ColorScheme) {
    private val typeface = ResourcesCompat.getFont(context, R.font.google_sans_flex)

    private fun text(size: Float, weight: Int, color: Color) = TextPaint(Paint.ANTI_ALIAS_FLAG).also {
        it.typeface = typeface
        it.fontVariationSettings = "'wght' $weight, 'ROND' 100, 'opsz' ${size.coerceIn(6f, 144f)}"
        it.textSize = size
        it.color = color.toArgb()
    }

    private fun fill(color: Color) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color.toArgb() }

    /** [y] es el borde superior del texto, no la línea base. */
    private fun Canvas.line(s: String, x: Float, y: Float, p: TextPaint, max: Float = 960f, align: Paint.Align = Paint.Align.LEFT) {
        p.textAlign = align
        drawText(TextUtils.ellipsize(s, p, max, TextUtils.TruncateAt.END).toString(), x, y - p.ascent() * 0.92f, p)
    }

    /** Texto en varias líneas; devuelve el alto que ocupa. */
    private fun Canvas.paragraph(s: String, x: Float, y: Float, width: Int, p: TextPaint, lines: Int, center: Boolean = false): Int {
        p.textAlign = Paint.Align.LEFT
        val layout = StaticLayout.Builder.obtain(s, 0, s.length, p, width)
            .setAlignment(if (center) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).build()
        save(); translate(x, y); layout.draw(this); restore()
        return layout.height
    }

    private fun Canvas.round(x: Float, y: Float, w: Float, h: Float, r: Float, color: Color) = drawRoundRect(x, y, x + w, y + h, r, r, fill(color))

    private fun Canvas.blob(cx: Float, cy: Float, r: Float, color: Color) {
        val path = Path()
        for (i in 0..360 step 2) {
            val a = (i * PI / 180).toFloat()
            val k = r * blobRadius(a)
            val x = cx + k * cos(a)
            val y = cy + k * sin(a)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, fill(color))
    }

    private suspend fun load(url: String?): Bitmap? = url?.let {
        suspendRunCatching {
            val request = ImageRequest.Builder(context).data(it).size(720).allowHardware(false).build()
            (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap()
        }.getOrNull()
    }

    /** Portada recortada al cuadrado; sin ella queda el hueco del color de fondo. */
    private fun Canvas.cover(b: Bitmap?, x: Float, y: Float, size: Float, radius: Float) {
        val box = RectF(x, y, x + size, y + size)
        val paint = fill(c.surfaceContainerHigh)
        if (b != null) {
            val scale = size / minOf(b.width, b.height)
            paint.shader = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply { setScale(scale, scale); postTranslate(x - (b.width * scale - size) / 2, y - (b.height * scale - size) / 2) })
            }
            paint.isFilterBitmap = true
        }
        drawRoundRect(box, radius, radius, paint)
    }

    private fun canvas(): Pair<Bitmap, Canvas> {
        val bitmap = createBitmap(W, H)
        return bitmap to Canvas(bitmap).apply { drawColor(c.background.toArgb()) }
    }

    private fun Canvas.footer() = line("github.com/JotnarDev/skald", W / 2f, H - 88f, text(32f, 600, c.onSurfaceVariant), align = Paint.Align.CENTER)

    suspend fun summary(s: ReplaySummary, spokenCovers: Map<String, String>): Bitmap {
        val artist = s.topArtists.firstOrNull()
        val songs = s.topSongs.take(3)
        val book = s.spoken.firstOrNull { !it.podcast } ?: s.spoken.firstOrNull()
        val artistArt = load(artist?.cover)
        val songArt = songs.map { load(it.play.cover) }
        val bookArt = load(book?.let { spokenCovers[it.itemId] })
        val label = text(36f, 650, c.onSurfaceVariant)

        val blocks = mutableListOf<Block>()
        blocks += Block(208) { y ->
            line(str(R.string.skald_replay_2), 64f, y, text(46f, 700, c.primary))
            line(s.name.replaceFirstChar { it.uppercase() }, 60f, y + 62, text(120f, 850, c.onSurface), 940f)
        }
        blocks += Block(340) { y ->
            round(48f, y, 984f, 340f, 56f, c.primary)
            line(Replay.number(s.minutes), 92f, y + 36, text(196f, 850, c.onPrimary))
            line(plural(R.plurals.minutes_listened, s.minutes), 96f, y + 246, text(48f, 700, c.onPrimary))
        }
        if (artist != null) blocks += Block(248) { y ->
            line(str(R.string.top_artist_3), 64f, y, label)
            cover(artistArt, 64f, y + 58, 190f, 95f)
            line(artist.name, 288f, y + 90, text(62f, 800, c.onSurface), 730f)
            line(plural(R.plurals.minutes_and_artists, s.artists, Replay.number(artist.minutes), s.artists), 290f, y + 172, text(34f, 400, c.onSurfaceVariant))
        }
        if (songs.isNotEmpty()) blocks += Block(58 + 124 * songs.size - 20) { y ->
            line(str(R.string.top_songs), 64f, y, label)
            songs.forEachIndexed { i, t ->
                val row = y + 58 + i * 124
                line("${i + 1}", 66f, row + 24, text(46f, 850, if (i == 0) c.primary else c.onSurfaceVariant))
                cover(songArt[i], 126f, row, 104f, 24f)
                val plays = plural(R.plurals.plays, t.count)
                val playsPaint = text(32f, 600, c.onSurfaceVariant)
                line(plays, 1016f, row + 34, playsPaint, 300f, Paint.Align.RIGHT)
                val room = 1016f - 258f - playsPaint.measureText(plays) - 24f
                line(t.play.title, 258f, row + 8, text(42f, 700, c.onSurface), room)
                line(t.play.artist, 258f, row + 62, text(30f, 400, c.onSurfaceVariant), room)
            }
        }
        val peak = s.peakHour
        if (book != null || peak != null) blocks += Block(336) { y ->
            val wide = 984f
            if (book != null) {
                val w = if (peak != null) 572f else wide
                round(48f, y, w, 336f, 48f, c.tertiaryContainer)
                val ink = c.onTertiaryContainer
                line(if (book.podcast) str(R.string.top_podcast) else str(R.string.top_book_2), 86f, y + 28, text(34f, 700, ink))
                cover(bookArt, 86f, y + 88, 210f, 24f)
                val used = paragraph(book.title, 322f, y + 90, (48 + w - 30 - 322).toInt(), text(40f, 750, ink), 3)
                val (n, unit) = listened(book.sec)
                line("$n $unit", 322f, y + 104 + used, text(34f, 600, ink), 48 + w - 30 - 322)
            }
            if (peak != null) {
                val x = if (book != null) 640f else 48f
                val w = if (book != null) 392f else wide
                round(x, y, w, 336f, 48f, c.surfaceContainerHigh)
                line(str(R.string.listening_clock), x + 36, y + 30, text(32f, 700, c.onSurface))
                val max = s.clock.maxOrNull()?.coerceAtLeast(1) ?: 1
                val step = (w - 66f) / 24
                s.clock.forEachIndexed { i, m ->
                    val h = (160f * m / max).coerceAtLeast(8f)
                    round(x + 34 + i * step, y + 236 - h, step * 0.68f, h, 4f, if (m >= max * 0.8f) c.primary else c.outlineVariant)
                }
                line(str(R.string.peak_at, hourText(peak)), x + 36, y + 262, text(30f, 400, c.onSurfaceVariant))
            }
        }

        val (bitmap, canvas) = canvas()
        canvas.blob(930f, 170f, 290f, c.primaryContainer)
        // El sitio que sobra (sin libros o sin música) se reparte entre los bloques.
        val free = (H - 96 - 70 - blocks.sumOf { it.height }).coerceAtLeast(0)
        val gap = (free / blocks.size.coerceAtLeast(1)).coerceIn(28, 90)
        var y = 70f + ((free - gap * (blocks.size - 1)).coerceAtLeast(0) / 2f).coerceAtMost(200f)
        blocks.forEach { b -> b.draw.invoke(canvas, y); y += b.height + gap }
        canvas.footer()
        return bitmap
    }

    suspend fun slide(s: ReplaySummary, sl: ReplaySlide): Bitmap {
        val art = load(sl.art)
        val extras = sl.extras.take(3).map { load(it) }
        val (bitmap, canvas) = canvas()
        with(canvas) {
            val mid = W / 2f
            line(str(R.string.skald_replay, s.name.replaceFirstChar { it.uppercase() }), mid, 96f, text(36f, 650, c.onSurface), align = Paint.Align.CENTER)
            line(sl.lead, mid, 210f, text(64f, 800, c.onSurface), 960f, Paint.Align.CENTER)
            val blobColor = if (sl.book) c.tertiaryContainer else c.primary
            blob(mid, 770f, 450f, blobColor)
            var y = 1270f
            if (sl.art != null) {
                cover(art, mid - 330, 440f, 660f, if (sl.round) 330f else 64f)
                y += paragraph(sl.big, 60f, y, W - 120, text(96f, 850, c.onSurface), 2, center = true) + 24
                line("${sl.unit} ${sl.line}".trim(), mid, y, text(48f, 600, c.primary), 960f, Paint.Align.CENTER)
                y += 90
            } else {
                val ink = if (sl.book) c.onTertiaryContainer else c.onPrimary
                line(sl.big, mid, 620f, text(if (sl.big.length > 6) 150f else 240f, 850, ink), 720f, Paint.Align.CENTER)
                line(sl.unit, mid, 900f, text(64f, 700, ink), 720f, Paint.Align.CENTER)
                y += paragraph(sl.line, 80f, y, W - 160, text(56f, 750, c.onSurface), 3, center = true) + 40
            }
            if (sl.note.isNotEmpty()) paragraph(sl.note, 80f, y, W - 160, text(36f, 400, c.onSurfaceVariant), 2, center = true)
            val start = mid - (extras.size * 190 + (extras.size - 1) * 45) / 2f
            extras.forEachIndexed { i, b -> cover(b, start + i * 235, 1620f, 190f, 40f) }
            footer()
        }
        return bitmap
    }
}
