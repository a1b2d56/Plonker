package com.music.bitchord.playback

import android.os.Bundle
import android.os.Process
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.withContext

/**
 * What an app the system doesn't vouch for may do: play, pause, skip and seek,
 * and read what is playing. Not replace or add to the queue, which would be
 * the library by another door.
 */
private val UNTRUSTED_PLAYER_COMMANDS: Player.Commands =
    MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon()
        .removeAll(Player.COMMAND_SET_MEDIA_ITEM, Player.COMMAND_CHANGE_MEDIA_ITEMS)
        .build()

/**
 * The session's callback: who may connect, the app's own commands
 * ([perform]), and browsing and content resolution for Android Auto and
 * other MediaBrowser clients, which are [LibraryBrowser]'s.
 */
internal class SessionCallback(
    private val scope: CoroutineScope,
    private val library: LibraryBrowser,
    private val buttons: SessionButtons,
    private val player: () -> ExoPlayer?,
    /** Carries out an app command; false for one the service doesn't know. */
    private val perform: (session: MediaSession, action: String, args: Bundle) -> Boolean,
) : MediaLibrarySession.Callback {

    override fun onConnect(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
    ): MediaSession.ConnectionResult {
        // The app's own commands and the library are only for controllers the
        // system vouches for. Any other app on the phone gets the transport and
        // what is playing, and nothing that browses, searches, likes or queues.
        if (!isTrusted(session, controller)) {
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailablePlayerCommands(UNTRUSTED_PLAYER_COMMANDS)
                .setAvailableSessionCommands(androidx.media3.session.SessionCommands.EMPTY)
                .build()
        }
        val sessionCommands = SessionCommands.available()
        return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
            .setAvailablePlayerCommands(MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS)
            .setAvailableSessionCommands(sessionCommands)
            .build()
    }

    /**
     * This app and its widget, the media notification, Android Auto and
     * Automotive, and what Media3 calls trusted: holders of
     * MEDIA_CONTENT_CONTROL (System UI, Bluetooth, the Google app) and apps
     * the user let read notifications (Wear's companion among them).
     */
    private fun isTrusted(session: MediaSession, controller: MediaSession.ControllerInfo): Boolean =
        controller.uid == Process.myUid() ||
            controller.isTrusted ||
            session.isMediaNotificationController(controller) ||
            session.isAutoCompanionController(controller) ||
            session.isAutomotiveController(controller)

    override fun onPostConnect(session: MediaSession, controller: MediaSession.ControllerInfo) {
        buttons.onConnected(session, controller)
    }

    override fun onDisconnected(session: MediaSession, controller: MediaSession.ControllerInfo) {
        buttons.onDisconnected(controller)
    }

    override fun onCustomCommand(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        customCommand: SessionCommand,
        args: Bundle,
    ): ListenableFuture<SessionResult> {
        if (!perform(session, customCommand.customAction, args)) {
            return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
        }
        // The actual YouTube rating is asynchronous. The command itself has been accepted;
        // the notification is refreshed when the network write completes.
        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
    }

    // The browse tree, its search and the item lookups are [library]'s;
    // see [LibraryBrowser].
    override fun onGetLibraryRoot(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<MediaItem>> = library.onGetLibraryRoot(params)

    override fun onGetChildren(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        parentId: String,
        page: Int,
        pageSize: Int,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
        library.onGetChildren(session, browser, parentId, page, pageSize, params)

    override fun onGetItem(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        mediaId: String,
    ): ListenableFuture<LibraryResult<MediaItem>> = library.onGetItem(mediaId)

    override fun onPlaybackResumption(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
    ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future(Dispatchers.Main) {
        // 1. If player currently holds items in its queue, resume from it.
        // Read on the main thread: the player refuses to be touched from any
        // other, and off it this threw before the fallback was ever reached.
        val activePlayer = player()
        if (activePlayer != null && activePlayer.mediaItemCount > 0) {
            // A head unit gets the same bounded window used for queue
            // restoration, not a multi-megabyte Binder payload of thousands
            // of fully-described MediaItems.
            // (Ported from BitChord, github.com/kushagrasinghx/BitChord, GPL-3.0.)
            val count = activePlayer.mediaItemCount
            val currentIndex = activePlayer.currentMediaItemIndex.coerceIn(0, count - 1)
            val window = LastPlayed.window(count, currentIndex)
            val currentItems = window.map { activePlayer.getMediaItemAt(it) }
            val startIndex = currentIndex - window.first
            val startPositionMs = activePlayer.currentPosition.coerceAtLeast(0L)
            return@future MediaSession.MediaItemsWithStartPosition(
                ImmutableList.copyOf(currentItems),
                startIndex,
                startPositionMs,
            )
        }

        // 2. Nothing queued: what the library can offer a headset's play
        // button — see [LibraryBrowser.resumptionFallback]. That reads the
        // disk, so it goes back off the main thread.
        withContext(Dispatchers.IO) { library.resumptionFallback() }
    }

    override fun onSearch(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<Void>> = library.onSearch(session, browser, query, params)

    override fun onGetSearchResult(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        page: Int,
        pageSize: Int,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
        library.onGetSearchResult(query, page, pageSize, params)

    override fun onSetMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: List<MediaItem>,
        startIndex: Int,
        startPositionMs: Long,
    ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future(Dispatchers.IO) {
        val resolved = library.resolveMediaItems(mediaItems)
        val validIndex = startIndex.coerceIn(0, (resolved.size - 1).coerceAtLeast(0))
        MediaSession.MediaItemsWithStartPosition(
            ImmutableList.copyOf(resolved),
            validIndex,
            startPositionMs.coerceAtLeast(0L),
        )
    }

    override fun onAddMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: List<MediaItem>,
    ): ListenableFuture<List<MediaItem>> = scope.future(Dispatchers.IO) {
        library.resolveMediaItems(mediaItems)
    }
}
