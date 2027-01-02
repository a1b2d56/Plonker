package com.music.bitchord

import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.ui.screens.LibraryCollection
import com.music.bitchord.ui.navigation.AppDestination
import com.music.bitchord.ui.navigation.AppNavigator
import com.music.bitchord.ui.navigation.AppRoute
import com.music.bitchord.ui.navigation.resolvePeekDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The app's one back stack, with a list standing in for the view model's
 * release pages.
 *
 * The cases are the ones the old per-page flags got wrong: a page opened from
 * a route has to come back to that route, and a route opened over a page has
 * to come back to that page, however deep the two are interleaved.
 */
class AppNavigatorTest {
    private val releases = mutableListOf<String>()
    private lateinit var navigator: AppNavigator

    @Before
    fun setUp() {
        navigator = AppNavigator(
            detailDepth = { releases.size },
            popDetail = {
                if (releases.isEmpty()) {
                    false
                } else {
                    releases.removeAt(releases.lastIndex)
                    navigator.onDetailStackShrunk(releases.size)
                    true
                }
            },
            clearDetails = {
                releases.clear()
                navigator.onDetailStackShrunk(0)
            },
        )
    }

    @Test
    fun backUnwindsAPlaylistOpenedFromSpotifyUnderSettings() {
        navigator.push(AppRoute.Settings)
        navigator.push(AppRoute.AccountScrobbling)
        navigator.push(AppRoute.Spotify)
        releases += "spotify:playlist"
        releases += "artist"
        assertNull(navigator.visibleEntry())

        assertTrue(navigator.pop())
        assertEquals(listOf("spotify:playlist"), releases)
        assertNull(navigator.visibleRoute())
        assertTrue(navigator.pop())
        assertEquals(AppRoute.Spotify, navigator.visibleRoute())
        assertTrue(navigator.pop())
        assertEquals(AppRoute.AccountScrobbling, navigator.visibleRoute())
        assertTrue(navigator.pop())
        assertEquals(AppRoute.Settings, navigator.visibleRoute())
        assertTrue(navigator.pop())
        assertNull(navigator.visibleRoute())
        assertFalse(navigator.pop())
    }

    @Test
    fun settingsOverAReleaseComesBackToIt() {
        releases += "album"
        navigator.push(AppRoute.Settings)
        assertEquals(AppRoute.Settings, navigator.visibleRoute())
        // Already on screen: a second tap on the account button stays put.
        navigator.push(AppRoute.Settings)
        assertEquals(1, navigator.entries.size)

        assertTrue(navigator.pop())
        assertNull(navigator.visibleRoute())
        assertEquals(listOf("album"), releases)
        assertTrue(navigator.pop())
        assertTrue(releases.isEmpty())
    }

    @Test
    fun aReleaseRemovedUnderARouteDoesNotHideTheNextOne() {
        releases += "playlist"
        navigator.push(AppRoute.History)
        // Deleted from under the route, not popped.
        releases.clear()
        navigator.onDetailStackShrunk(0)

        releases += "album"
        assertNull(navigator.visibleRoute())
        assertTrue(navigator.pop())
        assertEquals(AppRoute.History, navigator.visibleRoute())
    }

    @Test
    fun pushAllStartsFromWhicheverRouteIsShowing() {
        navigator.push(AppRoute.Settings)
        navigator.pushAll(AppRoute.Settings, AppRoute.ListenTogether)
        assertEquals(listOf(AppRoute.Settings, AppRoute.ListenTogether), navigator.entries.map { it.route })
        navigator.pushAll(AppRoute.Settings, AppRoute.ListenTogether)
        assertEquals(2, navigator.entries.size)
    }

    @Test
    fun clearAndResetLeaveNothingBehind() {
        navigator.push(AppRoute.Spotify)
        releases += "spotify:playlist"
        navigator.clear()
        assertTrue(navigator.entries.isEmpty())
        assertTrue(releases.isEmpty())
        assertFalse(navigator.pop())

        releases += "album"
        navigator.reset(AppRoute.Settings, AppRoute.ListenTogether)
        assertTrue(releases.isEmpty())
        assertEquals(AppRoute.ListenTogether, navigator.visibleRoute())
    }

    @Test
    fun showAllIsARouteLikeAnyOther() {
        val page = AppRoute.LibraryShowAll(LibraryCollection("Playlists"), "night")
        navigator.push(page)
        assertEquals(page, navigator.visibleRoute())
        releases += "playlist"
        assertTrue(navigator.pop())
        assertEquals(page, navigator.visibleRoute())
    }

    @Test
    fun backPreviewReturnsToArtistSlotWhenAlbumWasOpenedFromShowAll() {
        releases += "artist"
        navigator.push(AppRoute.ArtistShelf("artist", HomeShelf("Albums", emptyList())))
        releases += "album"
        assertEquals(AppDestination.Release("artist"), navigator.previousDestination(releases, 0))
        assertTrue(navigator.pop())
        assertTrue(navigator.visibleRoute() is AppRoute.ArtistShelf)
        assertEquals("artist", releases.single())
    }

    @Test
    fun previousDestinationTracksInterleavedRoutesAndDetails() {
        assertNull(navigator.previousDestination(releases, fallbackTabIndex = 0))

        navigator.push(AppRoute.Settings)
        assertEquals(AppDestination.Tab(0), navigator.previousDestination(releases, fallbackTabIndex = 0))

        navigator.push(AppRoute.Spotify)
        val settingsEntry = navigator.entries[0]
        assertEquals(AppDestination.Route(settingsEntry), navigator.previousDestination(releases, fallbackTabIndex = 0))

        releases += "playlist:1"
        val spotifyEntry = navigator.entries[1]
        assertEquals(AppDestination.Route(spotifyEntry), navigator.previousDestination(releases, fallbackTabIndex = 0))

        releases += "artist:1"
        assertEquals(AppDestination.Release("playlist:1"), navigator.previousDestination(releases, fallbackTabIndex = 0))

        navigator.push(AppRoute.History)
        assertEquals(AppDestination.Release("artist:1"), navigator.previousDestination(releases, fallbackTabIndex = 0))
    }

    @Test
    fun resolvePeekDestinationSkipsActiveAndStillTransitioningKeys() {
        navigator.push(AppRoute.Settings)
        navigator.push(AppRoute.Sources)
        val settings = AppDestination.Route(navigator.entries[0])
        val sources = AppDestination.Route(navigator.entries[1])
        val release = AppDestination.Release("album:1")

        assertNull(resolvePeekDestination(null, sources, emptySet()))
        assertNull(resolvePeekDestination(sources, sources, emptySet()))
        assertNull(resolvePeekDestination(settings, sources, setOf(settings.key, sources.key)))
        assertEquals(settings, resolvePeekDestination(settings, sources, setOf(sources.key)))
        assertNull(resolvePeekDestination(release, sources, setOf(release.key, sources.key)))
        assertEquals(release, resolvePeekDestination(release, sources, setOf(sources.key)))
    }
}
