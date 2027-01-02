package com.music.bitchord.ui.screens

import com.music.bitchord.ui.components.SearchField
import com.music.bitchord.ui.components.rememberPinchGridState
import com.music.bitchord.ui.motion.MornyeMotion
import com.music.bitchord.ui.motion.mornyeLoadedReveal
import com.music.bitchord.ui.motion.rememberMornyeLoadedAlphaState
import com.music.bitchord.ui.motion.rememberMotionPace
import com.music.bitchord.ui.motion.rememberReduceMotion
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable

import com.music.bitchord.sharedui.resources.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import com.music.bitchord.ui.components.ShelfRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.model.LibraryPage
import com.music.bitchord.data.model.MusicSearchIndex
import com.music.bitchord.data.model.PlaylistTag
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.settings.LibraryViewType
import com.music.bitchord.ui.AppUi
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.components.LIBRARY_GRID_SPACING
import com.music.bitchord.ui.components.MessageState
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.PillSegmentedControl
import com.music.bitchord.ui.components.PullToRefresh
import com.music.bitchord.ui.components.SHELF_CARD_WIDTH
import com.music.bitchord.ui.components.libraryGrid
import com.music.bitchord.ui.components.librarySkeleton
import com.music.bitchord.ui.motion.Reveal
import com.music.bitchord.ui.motion.rememberRevealedSections

/**
 * The signed-in library: the saved collections, as shelves of cards.
 *
 * Deliberately only the collections. This page used to end with two runs of
 * track rows — "Liked Music" and "Songs" — which are two overlapping answers
 * to the same question and read as one list that couldn't make up its mind: a
 * track that stopped being liked didn't leave the page, it moved down it, into
 * a section most people had taken for more of the same. Liked Music is a
 * playlist, and it is reached the way every other playlist here is, by opening
 * its card.
 *
 * The liked list is still fetched — it is what the rest of the app reads a
 * track's rating off (see MainViewModel's `likeStatuses`); it just isn't a
 * second place to browse it.
 */
/**
 * The Library's segments.
 *
 * One bar, and what is under it is one kind of thing at a time: what is on
 * this device, the playlists, the artists, the albums.
 */
enum class LibrarySegment {
    Device,
    Playlists,
    Artists,
    Albums,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    signedIn: Boolean,
    state: UiState<LibraryPage>,
    listState: LazyListState,
    onShelfItemClick: (ShelfItem) -> Unit,
    onShelfItemLongPress: (ShelfItem) -> Unit,
    onNewPlaylist: () -> Unit,
    onImportSpotifyPlaylist: (() -> Unit)? = null,
    onImportPlaylistFile: (() -> Unit)? = null,
    /**
     * A shelf's "Show all" — every shelf's row here stops at five cards (see
     * [LibraryGridShelf]), so this is the only way to reach whatever didn't
     * fit.
     */
    onShowAll: (LibraryCollection, String) -> Unit,
    /**
     * The way in to Replay at the head of the page — the row of Replay cards,
     * their placeholders while the history is read, or nothing at all.
     */
    replay: @Composable () -> Unit,
    onSignIn: () -> Unit,
    onRetry: () -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    pullState: PullToRefreshState,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues,
    /**
     * The device's folders — downloads, local files, the remote libraries this
     * build supports — drawn as a list under the Replay cards. Built by the
     * app, since which of those exist is the platform's business.
     */
    links: List<LibraryLink>,
    /**
     * The "On device" shelf under that list: the releases kept on this device
     * whole. Left off the page entirely while there are none.
     */
    deviceItems: List<ShelfItem>,
    /** The big "Library" heading; the desktop's pages carry none. */
    showTitle: Boolean = true,
    /**
     * Opens the playlists' tags for naming, ordering and deleting, from the
     * tile beside their chips. Null leaves the tile off.
     */
    onEditTags: (() -> Unit)? = null,
) {
    val pinnedPlaylists by AppUi.host.pinnedPlaylists.collectAsStateWithLifecycle()
    val playlistTags by AppUi.host.playlistTags.collectAsStateWithLifecycle()
    // The tag the playlists are narrowed to, or null for all of them. A tag
    // deleted while chosen lets go of the playlists with it.
    var tagFilter by rememberSaveable { mutableStateOf<String?>(null) }
    val activeTag = playlistTags.tags.firstOrNull { it.id == tagFilter }
    val onDevice = stringResource(Res.string.on_device)
    var segment by rememberSaveable { mutableStateOf(LibrarySegment.Device) }
    var queries by rememberSaveable { mutableStateOf(emptyMap<String, String>()) }
    val query = queries[segment.name].orEmpty()
    val setQuery: (String) -> Unit = { value -> queries = queries + (segment.name to value) }
    val shelves = (state as? UiState.Success)?.data?.shelves.orEmpty()
    val collections = remember(segment, shelves, onDevice, activeTag, signedIn) {
        segment.collections(shelves, onDevice, activeTag, signedIn)
    }
    val previews = collections.mapNotNull { collection ->
        val shelf = remember(collection, shelves, deviceItems, playlistTags) {
            collection.resolve(shelves, deviceItems, playlistTags)
        }
        val index = remember(shelf.items) { LibraryShelfIndex(shelf.items) }
        val rows = remember(index, query, pinnedPlaylists) { index.rows(query, pinnedPlaylists) }
        if (rows.isEmpty() && (!collection.canCreatePlaylist || query.isNotBlank())) null
        else LibraryPreview(collection, shelf.subtitle, rows)
    }
    val linkIndex = remember(links) { MusicSearchIndex(links) { it.item.title } }
    val visibleLinks = remember(segment, linkIndex, query) {
        if (segment == LibrarySegment.Device) linkIndex.matching(query) else emptyList()
    }
    val revealedSections = rememberRevealedSections()

    val loadedAlpha = rememberMornyeLoadedAlphaState(state)
    PullToRefresh(
        refreshing = refreshing,
        onRefresh = onRefresh,
        state = pullState,
        modifier = modifier,
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .mornyeLoadedReveal(loadedAlpha),
            contentPadding = contentPadding,
        ) {
            if (showTitle) {
                item {
                    Text(
                        text = stringResource(Res.string.library),
                        style = MaterialTheme.typography.displayLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 8.dp),
                    )
                }
            }
            item(key = "replay") { replay() }
            item(key = "segments") {
                LibrarySegmentBar(
                    selected = segment,
                    onSelect = { segment = it },
                    onCreate = onNewPlaylist,
                    modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
                )
            }
            item(key = "search") {
                SearchField(
                    query = query,
                    onQueryChange = setQuery,
                    onSubmit = {},
                    placeholder = stringResource(Res.string.library_search_hint),
                    modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
                )
            }

            if (visibleLinks.isNotEmpty()) {
                item(key = "links") {
                    Reveal(key = "links", index = 0, seen = revealedSections) {
                        LibraryLinkList(links = visibleLinks, onClick = onShelfItemClick)
                    }
                }
            }
            if (segment == LibrarySegment.Playlists && playlistTags.tags.isNotEmpty()) {
                item(key = "tags") {
                    PlaylistTagBar(
                        tags = playlistTags.tags,
                        selected = activeTag?.id,
                        onSelect = { tagFilter = it },
                        onEdit = onEditTags,
                        modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
                    )
                }
            }
            previews.forEachIndexed { position, preview ->
                val key = "shelf:${preview.collection.source ?: "device"}:${preview.collection.title}"
                item(key = key) {
                    Reveal(key = key, index = position + if (visibleLinks.isEmpty()) 0 else 1, seen = revealedSections) {
                        LibraryGridShelf(
                            preview = preview,
                            onItemClick = onShelfItemClick,
                            onItemLongPress = onShelfItemLongPress,
                            onShowAll = { onShowAll(preview.collection, query) },
                            pinnedPlaylists = pinnedPlaylists,
                            leadingCard = if (preview.collection.canCreatePlaylist && query.isBlank()) {
                                { PlaylistActions(onNewPlaylist, onImportSpotifyPlaylist, onImportPlaylistFile) }
                            } else null,
                        )
                    }
                }
            }
            if (previews.isEmpty() && visibleLinks.isEmpty() &&
                (segment == LibrarySegment.Device || !signedIn || state is UiState.Success)
            ) {
                item(key = "empty") {
                    LibraryEmptySegment(
                        when {
                            query.isNotBlank() -> stringResource(Res.string.library_no_matches)
                            segment == LibrarySegment.Playlists && activeTag != null -> stringResource(Res.string.library_tag_empty)
                            else -> null
                        },
                    )
                }
            }

            if (!signedIn) {
                item {
                    MessageState(
                        message = stringResource(Res.string.library_sign_in_description),
                        actionLabel = stringResource(Res.string.sign_in),
                        onAction = onSignIn,
                    )
                }
            }
            when (state) {
                is UiState.Loading -> if (showsLibrarySkeleton(signedIn, state)) librarySkeleton()
                is UiState.Error -> item {
                    MessageState(state.message, actionLabel = stringResource(Res.string.retry), onAction = onRetry)
                }
                else -> Unit
            }
        }
    }
}

/**
 * The bar: the four segments, and the tile that makes a new folder.
 */
@Composable
private fun LibrarySegmentBar(
    selected: LibrarySegment,
    onSelect: (LibrarySegment) -> Unit,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val labels = listOf(
        stringResource(Res.string.on_device),
        stringResource(Res.string.playlists),
        stringResource(Res.string.artists),
        stringResource(Res.string.albums),
    )
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The track the selection slides along; it scrolls when the labels
        // outgrow it, as in a longer language.
        PillSegmentedControl(
            options = labels,
            selectedIndex = LibrarySegment.entries.indexOf(selected),
            onSelect = { onSelect(LibrarySegment.entries[it]) },
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = BitChordIcons.Plus,
            contentDescription = stringResource(Res.string.new_playlist),
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.10f))
                .clickable(onClick = onCreate)
                .padding(8.dp),
        )
    }
}

/** What a segment with nothing in it says: [text], or the usual line when null. */
@Composable
private fun LibraryEmptySegment(text: String? = null) {
    Text(
        text = text ?: stringResource(Res.string.library_empty_segment),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 26.dp),
    )
}

/**
 * The playlists' tags in the app's one look for "pick one of these": All,
 * then each tag in the listener's order, and beside them the tile that opens
 * them for editing.
 */
@Composable
private fun PlaylistTagBar(
    tags: List<PlaylistTag>,
    selected: String?,
    onSelect: (String?) -> Unit,
    onEdit: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PillSegmentedControl(
            options = listOf(stringResource(Res.string.library_tags_all)) + tags.map { it.name },
            selectedIndex = if (selected == null) 0 else tags.indexOfFirst { it.id == selected } + 1,
            onSelect = { index -> onSelect(tags.getOrNull(index - 1)?.id) },
            modifier = Modifier.weight(1f),
        )
        if (onEdit != null) {
            Icon(
                imageVector = BitChordIcons.Tag,
                contentDescription = stringResource(Res.string.library_tags_edit),
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.10f))
                    .clickable(onClick = onEdit)
                    .padding(8.dp),
            )
        }
    }
}

/** One of the Library's folder rows: the page [item] opens, behind [icon]. */
/** [logo], when set, is drawn in place of [icon] — a service's own mark. */
data class LibraryLink(val item: ShelfItem, val icon: ImageVector, val logo: DrawableResource? = null)

/**
 * The folders as a plain list — icon, name, chevron, hairlines between — the
 * way a music app's library has always opened, rather than as cards that all
 * look alike because none of them has artwork.
 */
@Composable
fun LibraryLinkList(links: List<LibraryLink>, onClick: (ShelfItem) -> Unit) {
    Column(Modifier.padding(top = 4.dp, bottom = 22.dp)) {
        links.forEachIndexed { index, link ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .clickable { onClick(link.item) }
                    .padding(horizontal = PAGE_GUTTER),
            ) {
                if (link.logo != null) {
                    // A mark, not a glyph: white on dark, black on light, with
                    // its cut-outs left clear.
                    Icon(
                        painter = painterResource(link.logo),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(LINK_ICON_SIZE),
                    )
                } else {
                    Icon(
                        imageVector = link.icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(LINK_ICON_SIZE),
                    )
                }
                Spacer(Modifier.width(LINK_ICON_GAP))
                Text(
                    text = link.item.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = BitChordIcons.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .6f),
                    modifier = Modifier.size(20.dp),
                )
            }
            if (index < links.lastIndex) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = PAGE_GUTTER + LINK_ICON_SIZE + LINK_ICON_GAP),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }
    }
}

private val LINK_ICON_SIZE = 24.dp
private val LINK_ICON_GAP = 16.dp

@Composable
private fun PlaylistActions(
    onNewPlaylist: () -> Unit,
    onImportSpotifyPlaylist: (() -> Unit)?,
    onImportPlaylistFile: (() -> Unit)?,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING)) {
        NewShelfCard(
            icon = BitChordIcons.Plus,
            label = stringResource(Res.string.new_playlist),
            subtitle = stringResource(Res.string.saved_to_youtube_music),
            onClick = onNewPlaylist,
        )
        if (onImportSpotifyPlaylist != null) {
            NewShelfCard(
                icon = BitChordIcons.Download,
                label = stringResource(Res.string.import_spotify),
                subtitle = stringResource(Res.string.import_spotify_subtitle),
                onClick = onImportSpotifyPlaylist,
                logo = Res.drawable.spotify_logo,
            )
        }
        if (onImportPlaylistFile != null) {
            NewShelfCard(
                icon = BitChordIcons.ListView,
                label = stringResource(Res.string.import_playlist_file),
                subtitle = stringResource(Res.string.import_playlist_file_subtitle),
                onClick = onImportPlaylistFile,
            )
        }
    }
}

private data class LibraryPreview(
    val collection: LibraryCollection,
    val subtitle: String,
    val rows: List<LibraryCard>,
)

/** A Library shelf's preview row never swipes past this many cards. */
private const val LIBRARY_ROW_MAX_ITEMS = 5

/**
 * A short preview with a link to [LibraryCollectionPage] even for small collections.
 * [leadingCard] occupies the first slot when the playlist actions are visible.
 */
@Composable
private fun LibraryGridShelf(
    preview: LibraryPreview,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    onShowAll: () -> Unit,
    leadingCard: (@Composable () -> Unit)? = null,
    pinnedPlaylists: List<String> = emptyList(),
) {
    val leadingCount = if (leadingCard != null) 1 else 0
    val visibleItems = preview.rows.take(LIBRARY_ROW_MAX_ITEMS - leadingCount)
    Column(Modifier.padding(bottom = 26.dp)) {
        SectionHeader(
            title = preview.collection.title,
            subtitle = preview.subtitle,
            onShowAll = onShowAll.takeIf { preview.rows.isNotEmpty() },
        )
        ShelfRow(
            contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
            horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING),
        ) {
            leadingCard?.let { card -> item(key = "leading") { card() } }
            items(visibleItems, key = { it.key }) { (_, item) ->
                ShelfCard(
                    item = item,
                    onClick = { onItemClick(item) },
                    onLongPress = if (preview.collection.artistShelf || item.browseId == null) null else {
                        { onItemLongPress(item) }
                    },
                    isPinned = item.browseId != null && item.browseId in pinnedPlaylists,
                )
            }
        }
    }
}

/** A shared grid state keeps the same scroll anchor when switching between rows and covers. */
@Composable
fun LibraryCollectionPage(
    collection: LibraryCollection,
    view: LibraryViewType,
    state: UiState<LibraryPage>,
    deviceItems: List<ShelfItem>,
    initialQuery: String,
    gridState: LazyGridState,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onNewPlaylist: (() -> Unit)? = null,
) {
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    val tags by AppUi.host.playlistTags.collectAsStateWithLifecycle()
    val shelves = (state as? UiState.Success)?.data?.shelves.orEmpty()
    val shelf = remember(collection, shelves, deviceItems, tags) { collection.resolve(shelves, deviceItems, tags) }
    val pinnedPlaylists by AppUi.host.pinnedPlaylists.collectAsStateWithLifecycle()
    val librarySort by AppUi.host.librarySort.collectAsStateWithLifecycle()
    val index = remember(shelf.items) { LibraryShelfIndex(shelf.items) }
    val rows = remember(index, pinnedPlaylists, librarySort, query) {
        index.rows(query, pinnedPlaylists, librarySort)
    }
    val pace = rememberMotionPace()
    val reduceMotion = rememberReduceMotion()
    val asList = view == LibraryViewType.LIST
    BoxWithConstraints(modifier.fillMaxSize()) {
        val grid = libraryGrid(maxWidth - PAGE_GUTTER * 2)
        val pinchGrid = rememberPinchGridState(grid.columns)
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (asList) 1 else pinchGrid.columns),
            state = gridState,
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING),
            verticalArrangement = Arrangement.spacedBy(if (asList) 8.dp else 20.dp),
            modifier = Modifier
                .then(if (asList) Modifier else pinchGrid.gridModifier)
                .padding(horizontal = PAGE_GUTTER),
        ) {
            item(key = "search", span = { GridItemSpan(maxLineSpan) }) {
                SearchField(
                    query = query,
                    onQueryChange = {
                        query = it
                        gridState.requestScrollToItem(0)
                    },
                    onSubmit = {},
                    placeholder = stringResource(Res.string.library_search_hint),
                )
            }
            if (rows.isEmpty()) {
                item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    LibraryEmptySegment(if (query.isNotBlank()) stringResource(Res.string.library_no_matches) else null)
                }
            }
            if (onNewPlaylist != null && query.isBlank()) {
                item(key = "leading", contentType = "create") {
                    val label = stringResource(Res.string.new_playlist)
                    if (asList) {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable(onClick = onNewPlaylist).padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = BitChordIcons.Plus,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(7.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                        }
                    } else {
                        NewShelfCard(
                            icon = BitChordIcons.Plus,
                            label = label,
                            subtitle = stringResource(Res.string.saved_to_youtube_music),
                            onClick = onNewPlaylist,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            items(rows, key = { it.key }, contentType = { view }) { (_, item) ->
                val placement = Modifier.fillMaxWidth().animateItem(
                    placementSpec = MornyeMotion.glassMorphSpring<IntOffset>(pace = pace, reduceMotion = reduceMotion),
                )
                val pinned = item.browseId != null && item.browseId in pinnedPlaylists
                val menu: (() -> Unit)? = if (collection.artistShelf || item.browseId == null) null else {
                    { onItemLongPress(item) }
                }
                if (asList) {
                    CompactTrackRow(
                        title = item.title,
                        subtitle = localizeCardSubtitle(item.subtitle),
                        thumbnailUrl = item.thumbnailUrl,
                        onClick = { onItemClick(item) },
                        onLongPress = menu,
                        modifier = placement,
                        browseId = item.browseId,
                        isPinned = pinned,
                    )
                } else {
                    ShelfCard(
                        item = item,
                        onClick = { onItemClick(item) },
                        onLongPress = menu,
                        modifier = placement,
                        isPinned = pinned,
                    )
                }
            }
        }
    }
}

/**
 * Whether the library's loading skeleton belongs on the page. Signed out, the
 * account's library is never fetched, so the state stays Loading for good: a
 * skeleton there would sweep its shimmer on every frame for a page that is
 * never coming.
 */
internal fun showsLibrarySkeleton(signedIn: Boolean, state: UiState<*>): Boolean =
    signedIn && state is UiState.Loading
