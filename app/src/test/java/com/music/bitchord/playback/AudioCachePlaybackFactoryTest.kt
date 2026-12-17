package com.music.bitchord.playback

import android.net.TestUri
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import org.junit.Assert.assertEquals
import org.junit.Test

@UnstableApi
class AudioCachePlaybackFactoryTest {

    private class FakeDataSource(private val tag: String) : DataSource {
        val listeners = mutableListOf<TransferListener>()
        var openedUri: Uri? = null

        override fun addTransferListener(transferListener: TransferListener) {
            listeners += transferListener
        }

        override fun open(dataSpec: DataSpec): Long {
            openedUri = dataSpec.uri
            return 0L
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int = C.RESULT_END_OF_INPUT
        override fun getUri(): Uri? = openedUri
        override fun close() {}
    }

    private val dummyListener = object : TransferListener {
        override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}
        override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}
        override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) {}
        override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}
    }

    @Test
    fun `opening local file only instantiates upstream DataSource and forwards listeners`() {
        var upstreamCreated = 0
        var cachedCreated = 0
        lateinit var upstreamDs: FakeDataSource
        val factory = AudioCache.routePlaybackFactory(
            upstream = DataSource.Factory {
                upstreamCreated++
                FakeDataSource("upstream").also { upstreamDs = it }
            },
            cachedFactory = DataSource.Factory {
                cachedCreated++
                FakeDataSource("cached")
            },
            onCachedOpen = { error("Should not call onCachedOpen for local file") },
        )

        val ds = factory.createDataSource()
        ds.addTransferListener(dummyListener)
        assertEquals(0, upstreamCreated)
        assertEquals(0, cachedCreated)

        ds.open(DataSpec(TestUri("file:///music/track.flac")))

        assertEquals(1, upstreamCreated)
        assertEquals(0, cachedCreated)
        assertEquals(listOf(dummyListener), upstreamDs.listeners)
        ds.close()
    }

    @Test
    fun `opening remote track only instantiates cached DataSource and invokes onCachedOpen`() {
        var upstreamCreated = 0
        var cachedCreated = 0
        var onCachedCalls = 0
        lateinit var cachedDs: FakeDataSource
        val factory = AudioCache.routePlaybackFactory(
            upstream = DataSource.Factory {
                upstreamCreated++
                FakeDataSource("upstream")
            },
            cachedFactory = DataSource.Factory {
                cachedCreated++
                FakeDataSource("cached").also { cachedDs = it }
            },
            onCachedOpen = { onCachedCalls++ },
        )

        val ds = factory.createDataSource()
        ds.addTransferListener(dummyListener)
        ds.open(DataSpec(TestUri("bitchord://watch?v=abc12345678")))

        assertEquals(0, upstreamCreated)
        assertEquals(1, cachedCreated)
        assertEquals(1, onCachedCalls)
        assertEquals(listOf(dummyListener), cachedDs.listeners)
        ds.close()
    }
}
