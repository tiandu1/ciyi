package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FanLayoutTest {

    private val w = 1080f
    private val h = 2340f
    private val top = 200f
    private val r = 300f
    private val m = 90f
    private val ids = listOf("folder", "detail", "speak", "reset")

    @Test
    fun handIsPickedFromPressPosition() {
        assertTrue(FanLayout.pickHand(100f, w, null))
        assertFalse(FanLayout.pickHand(1000f, w, null))
        assertTrue(FanLayout.pickHand(540f, w, lastLeftHand = true))
        assertFalse(FanLayout.pickHand(540f, w, lastLeftHand = false))
        assertTrue(FanLayout.pickHand(530f, w, lastLeftHand = null))
    }

    @Test
    fun rightHandFanOpensUpLeft() {
        val origin = FanLayout.Point(900f, 1800f)
        val zones = FanLayout.mainZones(ids, origin, w, h, top, r, m, leftHand = false)
        assertEquals(4, zones.size)
        assertEquals(600f, zones[0].center.x, 0.5f)
        assertEquals(1800f, zones[0].center.y, 0.5f)
        assertEquals(900f, zones[3].center.x, 0.5f)
        assertEquals(1500f, zones[3].center.y, 0.5f)
        zones.forEach { assertTrue(it.center.x <= origin.x + 0.5f && it.center.y <= origin.y + 0.5f) }
    }

    @Test
    fun leftHandFanIsMirrored() {
        val origin = FanLayout.Point(180f, 1800f)
        val zones = FanLayout.mainZones(ids, origin, w, h, top, r, m, leftHand = true)
        assertEquals(480f, zones[0].center.x, 0.5f)
        assertEquals(1800f, zones[0].center.y, 0.5f)
        assertEquals(180f, zones[3].center.x, 0.5f)
        assertEquals(1500f, zones[3].center.y, 0.5f)
    }

    @Test
    fun fanFlipsDownNearTop() {
        val origin = FanLayout.Point(900f, 400f)
        val zones = FanLayout.mainZones(ids, origin, w, h, top, r, m, leftHand = false)
        assertEquals(700f, zones[3].center.y, 0.5f)
        zones.forEach { assertTrue(it.center.y >= origin.y - 0.5f) }
    }

    @Test
    fun zonesStayInsideScreen() {
        val origin = FanLayout.Point(1060f, 2320f)
        val zones = FanLayout.mainZones(ids, origin, w, h, top, r, m, leftHand = false)
        zones.forEach {
            assertTrue(it.center.x in m..(w - m))
            assertTrue(it.center.y in (top + m)..(h - m))
        }
    }

    @Test
    fun subZonesSpreadAroundAnchor() {
        val origin = FanLayout.Point(900f, 1800f)
        val main = FanLayout.mainZones(ids, origin, w, h, top, r, m, leftHand = false)
        val subs = FanLayout.subZones(listOf("a", "b", "c"), origin, main[0].center, w, h, top, r + 200f, m)
        assertEquals(3, subs.size)
        assertEquals(400f, subs[1].center.x, 0.5f)
        assertEquals(1800f, subs[1].center.y, 0.5f)
        assertTrue(subs[0].center.y < subs[2].center.y)
    }

    @Test
    fun edgePlacementDoesNotCollapseDistinctTargets() {
        for (width in listOf(320f, 393f, 600f)) {
            for (x in listOf(5f, width / 2, width - 5f)) {
                for (y in listOf(100f, 350f, 695f)) {
                    val origin = FanLayout.Point(x, y)
                    val main = FanLayout.mainZones(ids, origin, width, 700f, 80f, 118f, 44f,
                        FanLayout.pickHand(x, width, null))
                    val sub = FanLayout.subZones(listOf("a", "b", "c", "d", "all"), origin,
                        main.first().center, width, 700f, 80f, 198f, 44f)
                    for (zones in listOf(main, sub)) {
                        zones.forEach { z ->
                            assertTrue(z.center.x in 44f..(width - 44f))
                            assertTrue(z.center.y in 124f..656f)
                            assertEquals(z.id, FanLayout.hit(zones, z.center, 28f)?.id)
                        }
                        for (i in zones.indices) for (j in i + 1 until zones.size) {
                            assertTrue("overlap: width=$width x=$x y=$y", FanLayout.distance(zones[i].center, zones[j].center) >= 56f)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun hitTestUsesNearestWithinRadius() {
        val origin = FanLayout.Point(900f, 1800f)
        val zones = FanLayout.mainZones(ids, origin, w, h, top, r, m, leftHand = false)
        assertEquals("folder", FanLayout.hit(zones, FanLayout.Point(620f, 1810f), 100f)?.id)
        assertNotNull(FanLayout.hit(zones, zones[2].center, 1f))
        assertNull(FanLayout.hit(zones, origin, 100f))
    }
}
