package com.music.bitchord.data

import java.net.InetAddress
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class YouTubeAddressFamilyTest {
    private var now = 1_000_000L
    private var saved: String? = null
    private var network = "home"
    private val clock = MonotonicClock.nowMs
    private val v4 = InetAddress.getByName("142.250.190.78")
    private val v6 = InetAddress.getByName("2607:f8b0:4009:81b::200e")

    private val store = object : YouTubeAddressFamily.Store {
        override fun read(): String? = saved
        override fun write(value: String) {
            saved = value
        }
    }

    @BeforeTest
    fun setUp() {
        now = 1_000_000L
        saved = null
        network = "home"
        MonotonicClock.nowMs = { now }
        YouTubeAddressFamily.reset()
        YouTubeAddressFamily.install(store)
        YouTubeAddressFamily.networkKey = { network }
    }

    @AfterTest
    fun tearDown() {
        YouTubeAddressFamily.reset()
        MonotonicClock.nowMs = clock
    }

    @Test
    fun `a successful trial pins and persists the network`() {
        val trial = assertNotNull(YouTubeAddressFamily.beginTrial())
        assertTrue(YouTubeAddressFamily.ipv4Only())
        assertNull(saved)

        YouTubeAddressFamily.endTrial(trial, played = true)
        assertEquals("home", saved)

        YouTubeAddressFamily.reset()
        YouTubeAddressFamily.install(store)
        YouTubeAddressFamily.networkKey = { network }
        assertTrue(YouTubeAddressFamily.ipv4Only())
        assertNull(YouTubeAddressFamily.beginTrial())
    }

    @Test
    fun `a link refused over IPv4 too unpins the network and waits before trying again`() {
        val trial = assertNotNull(YouTubeAddressFamily.beginTrial())
        YouTubeAddressFamily.endTrial(trial, played = false)
        assertFalse(YouTubeAddressFamily.ipv4Only())
        assertNull(saved)

        now += 60_000
        assertNull(YouTubeAddressFamily.beginTrial())
        now += 30 * 60 * 1000L
        assertNotNull(YouTubeAddressFamily.beginTrial())
    }

    @Test
    fun `networks are judged on their own`() {
        val trial = assertNotNull(YouTubeAddressFamily.beginTrial())
        YouTubeAddressFamily.endTrial(trial, played = true)

        network = "mobile"
        assertFalse(YouTubeAddressFamily.ipv4Only())
        assertNotNull(YouTubeAddressFamily.beginTrial())
        assertEquals("home", saved)
    }

    @Test
    fun `only YouTube hosts lose IPv6 addresses when IPv4 is available`() {
        val both = listOf(v6, v4)
        assertEquals(both, YouTubeAddressFamily.addressesFor("rr3---sn-abc.googlevideo.com", both))

        YouTubeAddressFamily.endTrial(assertNotNull(YouTubeAddressFamily.beginTrial()), played = true)
        assertEquals(listOf(v4), YouTubeAddressFamily.addressesFor("rr3---sn-abc.googlevideo.com", both))
        assertEquals(listOf(v4), YouTubeAddressFamily.addressesFor("youtubei.googleapis.com", both))
        assertEquals(listOf(v4), YouTubeAddressFamily.addressesFor("music.youtube.com", both))
        assertEquals(both, YouTubeAddressFamily.addressesFor("lrclib.net", both))
        assertEquals(both, YouTubeAddressFamily.addressesFor("notyoutube.com", both))
        assertEquals(listOf(v6), YouTubeAddressFamily.addressesFor("music.youtube.com", listOf(v6)))
    }
}
