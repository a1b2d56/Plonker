package com.music.bitchord.data.lyrics

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Where the player gets its lyrics.
 *
 * Sources tried in [order] — the user's own priority list in Settings,
 * defaulting to [LyricsSource.offered]; a [hidden][LyricsSource.hidden] one is
 * never asked, whatever the saved settings say:
 *
 *  - [LrcRed] — Apple Music TTML filed by ISRC, and the catalogue
 *    [BiniLyrics] itself answers from.
 *  - [BetterLyrics], [PaxSenix] and [BiniLyrics] — Apple Music TTML,
 *    per-syllable, from three independent hosts so one having a bad day
 *    doesn't cost the timing.
 *  - [LyricsPlus] — the YouLy+ backend; finest timing of the lot, flakiest hosting.
 *  - [SimpMusicLyrics] — keyed on the video id, so it can't fetch the wrong edit.
 *  - [Unison] — contributed rather than licensed; thin, and occasionally the
 *    only place a track exists.
 *  - [NetEase] — word-timed where it has the song, and strongest where
 *    [KuGou] is.
 *  - [LrcLib], [Musixmatch], [KuGou] — line-synced only, but between them
 *    almost always up, and [KuGou] carries a lot that the others don't.
 *
 * The main providers race in parallel. The additional catalogues start together
 * when the first of them is reached, and Genius stays lazy. Answers are
 * taken in [order] so a fast response cannot jump ahead of a preferred source.
 *
 * A word-timed answer wins outright. Failing that, a line-timed one is taken
 * from the highest-priority source that had it — better a whole line lighting
 * up in sync than the right animation on lyrics that don't exist.
 *
 * ### Matching on the recording
 *
 * Everything above matches a *name*, and a name is ambiguous in a way that
 * matters: a single and its album cut share a title, an artist and very nearly
 * a length, and routinely differ in the words. An ISRC names one recording and
 * settles it. Several sources accept one, including [LastWaveLyrics], and
 * [BiniLyrics] is also the one that hands them out, reporting the ISRC of
 * whatever its own search matched.
 *
 * So the recording is settled *before* anybody is asked for words: one small
 * search against [BiniLyrics], whose answer is a name every other source can
 * use. It costs a round trip at the head of the lookup, which is why it is
 * capped at [IDENTIFY_TIMEOUT_MS] and why its result is kept against the video
 * id — a track asked about twice pays for this once. A downloaded or local file
 * can skip it entirely: its own tags name the recording, which is what the
 * [isrc] parameter is for.
 *
 * Only run when the user has [LyricsSource.BINI_LYRICS] enabled. It is a
 * request to a third party like any other, and a source somebody has turned off
 * is a source this app does not contact — not even for something it would only
 * use to help the sources they left on.
 */
object LyricsRepository {

    private const val CATALOGUE_TIMEOUT_MS = 8_000L
    private val extraCatalogues = setOf(
        LyricsSource.LASTWAVE,
        LyricsSource.ZARZ_LRC,
        LyricsSource.DEEZER,
        LyricsSource.QQ_MUSIC,
    )

    enum class Timing { PLAIN, LINE, WORD }

    /** Use the same timing in the picker and in the automatic provider ranking. */
    data class Result(val source: LyricsSource, val lines: List<LyricLine>) {
        // A timestamp on an instrumental break says nothing about the sung lines.
        val timing = when {
            lines.any { it.isWordSynced && it.text.isNotBlank() } -> Timing.WORD
            lines.any { it.isTimed && it.text.isNotBlank() } -> Timing.LINE
            else -> Timing.PLAIN
        }
    }

    /**
     * Where songs no source had lyrics for are kept between runs, see
     * [LyricsMisses]: the phone's cache directory. Null keeps them for this
     * run only.
     */
    @Volatile
    var missesDir: File? = null

    /**
     * Whether the device can reach the internet. Sources answer a failed
     * request the same as a song they have no lyrics for, so a lookup that
     * came back empty is remembered as a miss only if this held from its start
     * to its end. The app points this at its own connection check.
     */
    @Volatile
    var online: () -> Boolean = { true }

    internal val misses = LyricsMisses({ missesDir?.let { File(it, LyricsMisses.FILE_NAME) } })

    /**
     * [sources] is the user's pick from Settings; anything not in it is not
     * contacted at all. An empty set means no lyrics, which is the same answer
     * as switching the feature off. [order] is tried first-to-last; a source
     * missing from it (an upgrade that added one after the order was last
     * saved) falls in after everything named, in [LyricsSource]'s own order.
     *
     * [prioritizeSyllableSync] decides what happens once *something* has come
     * back: off, the highest-priority source's own answer is taken as-is,
     * word-synced or not — priority is priority, and second-guessing it with
     * more network calls after it has already answered is not what "first"
     * was supposed to mean. On, a merely line-synced answer is kept only as a
     * fallback, and the search keeps going through the rest of [order] for a
     * word-synced one, taking the top-priority source that has one.
     */
    suspend fun lyrics(
        videoId: String,
        title: String,
        artist: String,
        durationMs: Long,
        album: String? = null,
        sources: Set<LyricsSource> = LyricsSource.entries.toSet(),
        order: List<LyricsSource> = LyricsSource.entries,
        prioritizeSyllableSync: Boolean = false,
        isrc: String? = null,
        /**
         * Whether a song every source came back empty for is remembered for a
         * week and answered from that without asking ([LyricsMisses]). Off for
         * a source the listener picks by hand, which is asking again on purpose;
         * lyrics found that way still end the song's miss.
         */
        rememberMisses: Boolean = true,
        /** Called from the provider job itself, including for lazily-started providers. */
        onSourceStarted: ((LyricsSource) -> Unit)? = null,
        /**
         * Reports a completed provider attempt. A null result is a genuine miss;
         * a cancelled race loser is deliberately not reported as one.
         */
        onSourceResult: ((LyricsSource, Result?) -> Unit)? = null,
        /** Incomplete attempts, including cancelled race losers and transport failures, can be retried. */
        onSourceCancelled: ((LyricsSource) -> Unit)? = null,
    ): Result? = lyricsWith(
        videoId = videoId,
        title = title,
        artist = artist,
        durationMs = durationMs,
        album = album,
        sources = sources,
        order = order,
        prioritizeSyllableSync = prioritizeSyllableSync,
        isrc = isrc,
        rememberMisses = rememberMisses,
        onSourceStarted = onSourceStarted,
        onSourceResult = onSourceResult,
        onSourceCancelled = onSourceCancelled,
        identifyTrack = { trackTitle, trackArtist, trackDurationMs, trackAlbum ->
            BiniLyrics.identify(trackTitle, trackArtist, trackDurationMs, trackAlbum)
        },
        fetchSource = ::fetch,
    )

    internal suspend fun lyricsWith(
        videoId: String,
        title: String,
        artist: String,
        durationMs: Long,
        album: String? = null,
        sources: Set<LyricsSource> = LyricsSource.entries.toSet(),
        order: List<LyricsSource> = LyricsSource.entries,
        prioritizeSyllableSync: Boolean = false,
        isrc: String? = null,
        rememberMisses: Boolean = true,
        onSourceStarted: ((LyricsSource) -> Unit)? = null,
        onSourceResult: ((LyricsSource, Result?) -> Unit)? = null,
        onSourceCancelled: ((LyricsSource) -> Unit)? = null,
        catalogueTimeoutMs: Long = CATALOGUE_TIMEOUT_MS,
        identifyTrack: suspend (String, String, Long, String?) -> BiniLyrics.Hit?,
        fetchSource: suspend (
            LyricsSource,
            String,
            String,
            String,
            Long,
            String?,
            String?,
            BiniLyrics.Hit?,
            suspend (String) -> String?,
        ) -> List<LyricLine>?,
    ): Result? = coroutineScope {
        val sequence = (order + LyricsSource.offered)
            .distinct()
            .filter { it in sources && !it.hidden }

        // Every source asked came back empty for this song within the week.
        val asked = sequence.toSet()
        val remembering = rememberMisses && durationMs > 0 && asked.isNotEmpty() && videoId.isNotBlank()
        val completed = AtomicInteger()
        if (remembering && withContext(Dispatchers.IO) { misses.stands(videoId, asked) }) {
            return@coroutineScope null
        }
        val wasOnline = remembering && online()

        // Every source but [SimpMusicLyrics] is asked for a name, and
        // YouTube's is not the name anyone catalogued. Cleaned once, here,
        // rather than by whichever source thought to do it for itself.
        val searchTitle = title.forLyricsSearch()
        val searchArtist = artist.artistForLyricsSearch()

        // Start recording identification alongside sources that do not need an ISRC
        // or [BiniLyrics.Hit], so non-ISRC sources begin immediately while ISRC-aware
        // sources await the single shared identification result.
        val known = isrc?.takeIf { it.isNotBlank() } ?: isrcs[videoId]
        val identifyJob: Deferred<BiniLyrics.Hit?>? =
            if (known == null && LyricsSource.BINI_LYRICS in sequence) {
                async(Dispatchers.IO) {
                    identify(videoId, searchTitle, searchArtist, durationMs, album, identifyTrack)
                }
            } else {
                null
            }
        val resolveIdentity: suspend () -> TrackIdentity = {
            if (known != null) {
                TrackIdentity(isrc = known, hit = null)
            } else {
                val hit = identifyJob?.await()
                TrackIdentity(
                    isrc = hit?.isrc?.takeIf { it.isNotBlank() },
                    hit = hit,
                )
            }
        }
        val documents = SharedDocuments(this)

        // Genius is a plain text web scraper. To preserve bandwidth and avoid rate-limiting,
        // it starts lazily and is only contacted if all higher-priority synced sources miss.
        val racing: List<Pair<LyricsSource, Deferred<Result?>>> = sequence.map { source ->
            val deferred = source == LyricsSource.GENIUS || source in extraCatalogues
            val startMode = if (deferred) CoroutineStart.LAZY else CoroutineStart.DEFAULT
            source to async(Dispatchers.IO, start = startMode) {
                onSourceStarted?.invoke(source)
                try {
                    val identity = if (source.usesIdentity()) resolveIdentity() else NO_IDENTITY
                    suspend fun lookup() = fetchSource(
                        source,
                        videoId,
                        searchTitle,
                        searchArtist,
                        durationMs,
                        album,
                        identity.isrc,
                        identity.hit,
                        documents::get,
                    )
                    // A completed null is an empty match. Keep null outside the timeout
                    // block reserved for an incomplete catalogue request.
                    val lines = if (source in extraCatalogues) {
                        withTimeoutOrNull(catalogueTimeoutMs) { lookup().orEmpty() }
                    } else lookup().orEmpty()
                    ensureActive()
                    if (lines == null) {
                        onSourceCancelled?.invoke(source)
                        return@async null
                    }
                    val found = lines.takeIf { rows -> rows.any { it.text.isNotBlank() } }?.let { result(source, it) }
                    completed.incrementAndGet()
                    onSourceResult?.invoke(source, found)
                    found
                } catch (cancelled: CancellationException) {
                    onSourceCancelled?.invoke(source)
                    throw cancelled
                } catch (_: Exception) {
                    onSourceCancelled?.invoke(source)
                    null
                }
            }
        }

        val extra = racing.filter { it.first in extraCatalogues }
        val found = try {
            val choices = racing.map { (source, job) ->
                source to suspend {
                    // An earlier match costs no extra requests. On a miss the new
                    // catalogues share one wait, even if every one of them is slow.
                    if (source == extra.firstOrNull()?.first) extra.forEach { it.second.start() }
                    job.await()
                }
            }
            pick(choices, prioritizeSyllableSync)
        } finally {
            // Whoever lost the race is no longer worth waiting on, and
            // coroutineScope will not return while they are still running.
            identifyJob?.cancel()
            racing.forEach { it.second.cancel() }
            documents.cancel()
        }
        // Only a lookup that ran to its end gets here: one cancelled part way
        // is no verdict on the song. Lyrics found by any lookup, a source
        // picked by hand included, end a miss kept for the song.
        when {
            found != null -> if (videoId.isNotEmpty()) withContext(Dispatchers.IO) { misses.forget(videoId) }
            remembering && wasOnline && completed.get() == asked.size && online() ->
                withContext(Dispatchers.IO) { misses.remember(videoId, asked) }
        }
        found
    }

    /**
     * The first word-synced result in [racing] order; failing that, the first
     * line-synced one; failing that, the first plain one. Without
     * [prioritizeSyllableSync], the first timed result wins outright.
     *
     * Plain and line-synced are kept apart, so a plain answer from a source
     * high in the order (YouTube Music's often is one) can't shadow a
     * line-synced one further down. A result with nothing sung in it, only
     * breaks, is no lyrics at all: it neither wins nor stands in as plain.
     */
    internal suspend fun pick(
        racing: List<Pair<LyricsSource, suspend () -> Result?>>,
        prioritizeSyllableSync: Boolean,
    ): Result? {
        var lineSynced: Result? = null
        var plain: Result? = null
        for ((source, await) in racing) {
            // If we already found a line-synced or better result, skip Genius completely
            if ((lineSynced ?: plain) != null && source == LyricsSource.GENIUS) continue

            // A source that was cancelled on its own is skipped; this
            // call being cancelled is not, and stops here.
            val found = runCatching { await() }
                .onFailure { currentCoroutineContext().ensureActive() }
                .getOrNull()
                ?.takeIf { result -> result.lines.any { it.text.isNotBlank() } }
                ?: continue
            when (found.timing) {
                Timing.WORD -> return found
                Timing.LINE -> {
                    if (!prioritizeSyllableSync) return found
                    if (lineSynced == null) lineSynced = found
                }
                Timing.PLAIN -> if (plain == null) plain = found
            }
        }
        return lineSynced ?: plain
    }

    private suspend fun fetch(
        source: LyricsSource,
        videoId: String,
        title: String,
        artist: String,
        durationMs: Long,
        album: String?,
        isrc: String?,
        /** What [identify] already found, where it ran; saves a second search. */
        hit: BiniLyrics.Hit?,
        /** Fetches a document once per lookup, however many sources want it. */
        get: suspend (String) -> String?,
    ): List<LyricLine>? {
        val found = when (source) {
            LyricsSource.LRC_RED -> LrcRed.lyrics(title, artist, durationMs, isrc, get)
            LyricsSource.BETTER_LYRICS -> BetterLyrics.lyrics(title, artist, durationMs, album)
            LyricsSource.BETTER_LYRICS_PORTATO -> BetterLyrics.portato(title, artist, durationMs, album)
            LyricsSource.LYRICS_PLUS -> LyricsPlus.lyrics(title, artist, durationMs, album, isrc)
            LyricsSource.BINI_LYRICS ->
                (hit?.let { BiniLyrics.lyricsFor(it, get) }
                    ?: BiniLyrics.lyrics(title, artist, durationMs, album, isrc, get))
                    ?.also { remember(videoId, it.isrc) }
                    ?.lines
            LyricsSource.UNISON -> Unison.lyrics(title, artist, durationMs, album)
            LyricsSource.SIMP_MUSIC -> SimpMusicLyrics.lyrics(videoId, durationMs)
            LyricsSource.YOUTUBE_TRANSCRIPT -> YouTubeTranscriptLyrics.lyrics(videoId)
            LyricsSource.YOUTUBE_MUSIC -> YouTubeMusicLyrics.lyrics(videoId)
            LyricsSource.LRCLIB -> LrcLib.lyrics(title, artist, durationMs)
            LyricsSource.MUSIXMATCH -> Musixmatch.lyrics(title, artist, durationMs)
            LyricsSource.PAXSENIX -> PaxSenix.lyrics(title, artist, durationMs, album)
            LyricsSource.PAXSENIX_SPOTIFY -> PaxSenix.spotifyLyrics(title, artist, durationMs)
            LyricsSource.PAXSENIX_MUSIXMATCH -> PaxSenix.musixmatchLyrics(title, artist, durationMs)
            LyricsSource.NETEASE -> NetEase.lyrics(title, artist, durationMs)
            LyricsSource.KUGOU -> KuGou.lyrics(title, artist, durationMs, album)
            LyricsSource.MEGALOBIZ -> Megalobiz.lyrics(title, artist)
            LyricsSource.LASTWAVE -> LastWaveLyrics.lyrics(title, artist, durationMs, album, isrc, videoId)
            LyricsSource.ZARZ_LRC -> CatalogueLyrics.zarz(title, artist, durationMs)
            LyricsSource.DEEZER -> CatalogueLyrics.deezer(title, artist, durationMs)
            LyricsSource.QQ_MUSIC -> CatalogueLyrics.qqMusic(title, artist, durationMs)
            LyricsSource.GENIUS -> Genius.lyrics(title, artist)
        }
        return found
    }

    /**
     * Whichever source won, its lines get the same last pass: the answering
     * vocal split off the lead so it can be drawn under it. Done here rather
     * than in each parser because most of them write it as a bracket and only
     * [TtmlLyrics] knows it structurally — [withBackgroundVocals] leaves that
     * one's own split alone.
     */
    private fun result(source: LyricsSource, lines: List<LyricLine>) =
        Result(source, lines.withBackgroundVocals())

    /**
     * Longest the lookup will wait to find out which recording this is.
     *
     * Short on purpose. Knowing the recording makes every match better, but not
     * knowing it only puts things back where they were a release ago, and a
     * lyrics panel sitting empty because one host is having a slow morning is a
     * worse failure than a fuzzy match.
     */
    private const val IDENTIFY_TIMEOUT_MS = 2_500L

    private fun LyricsSource.usesIdentity(): Boolean =
        this == LyricsSource.LRC_RED ||
            this == LyricsSource.LYRICS_PLUS ||
            this == LyricsSource.LASTWAVE ||
            this == LyricsSource.BINI_LYRICS

    private data class TrackIdentity(val isrc: String?, val hit: BiniLyrics.Hit?)

    private val NO_IDENTITY = TrackIdentity(isrc = null, hit = null)

    /**
     * Recording identification run alongside non-ISRC sources.
     *
     * Capped at [IDENTIFY_TIMEOUT_MS] so ISRC-dependent sources fall back to
     * title/artist matching rather than waiting indefinitely.
     */
    private suspend fun identify(
        videoId: String,
        title: String,
        artist: String,
        durationMs: Long,
        album: String?,
        identifyTrack: suspend (String, String, Long, String?) -> BiniLyrics.Hit?,
    ): BiniLyrics.Hit? {
        val hit = withTimeoutOrNull(IDENTIFY_TIMEOUT_MS) {
            runCatching { identifyTrack(title, artist, durationMs, album) }
                .onFailure { currentCoroutineContext().ensureActive() }
                .getOrNull()
        }
        if (hit == null) return null
        remember(videoId, hit.isrc)
        return hit
    }

    /** How many recordings to keep in hand; see [isrcs]. */
    private const val REMEMBERED = 100

    /**
     * The recording behind a video id, once something has worked it out.
     *
     * Bounded, least-recently-used, and in memory only. This is a shortcut,
     * not a store: losing it costs one fuzzy match, which is what every lookup
     * did before any of this, and keeping it on disk would mean keeping a
     * wrong answer on disk too.
     */
    private val isrcs: MutableMap<String, String> = Collections.synchronizedMap(
        object : LinkedHashMap<String, String>(REMEMBERED, 0.75f, true) {
            override fun removeEldestEntry(eldest: Map.Entry<String, String>) = size > REMEMBERED
        },
    )

    private fun remember(videoId: String, isrc: String?) {
        if (isrc.isNullOrBlank() || videoId.isEmpty()) return
        isrcs.put(videoId, isrc)
    }

    /**
     * Documents fetched during one lookup, by URL, so two sources after the
     * same file make one request between them. That is the ordinary case, not
     * an edge: [BiniLyrics]' search answers with an [LrcRed] URL, and [LrcRed],
     * handed the ISRC that search found, asks for exactly that URL too.
     *
     * Each download runs in the lookup's own scope rather than the asking
     * source's, so the source that started it losing the race doesn't take
     * the other one's copy down with it; [cancel] ends whatever is left.
     */
    private class SharedDocuments(private val scope: CoroutineScope) {
        private val inFlight = ConcurrentHashMap<String, Deferred<String?>>()

        suspend fun get(url: String): String? =
            inFlight.computeIfAbsent(url) { scope.async(Dispatchers.IO) { lyricsGet(url) } }.await()

        fun cancel() = inFlight.values.forEach { it.cancel() }
    }
}
