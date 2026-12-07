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
    fun landscapeSafeBoundsKeepActionsAwayFromCutoutAndNavigationBar() {
        val bounds = FanLayout.Bounds(74f, 66f, 1148f, 654f)
        val origin = FanLayout.Point(611f, 146f)
        val margin = 99f
        val ids = listOf("folder", "detail", "speak", "reset", "edit")
        val zones = FanLayout.mainZones(ids, origin, bounds, 325f, margin, leftHand = true)
        assertEquals(ids, zones.map { it.id })
        zones.forEach { zone ->
            assertTrue(zone.center.x in (bounds.left + margin)..(bounds.right - margin))
            assertTrue(zone.center.y in (bounds.top + margin)..(bounds.bottom - margin))
            assertEquals(zone.id, FanLayout.hit(zones, zone.center, 77f)?.id)
        }
        for (i in zones.indices) for (j in i + 1 until zones.size) {
            assertTrue(FanLayout.distance(zones[i].center, zones[j].center) >= 154f)
        }
    }

    private fun assertCircleClearOfRect(center: FanLayout.Point, radius: Float, rect: FanLayout.Bounds) {
        val nearestX = center.x.coerceIn(rect.left, rect.right)
        val nearestY = center.y.coerceIn(rect.top, rect.bottom)
        val dx = center.x - nearestX
        val dy = center.y - nearestY
        assertTrue("circle ${center.x},${center.y} r=$radius overlaps rect ${rect.left},${rect.top},${rect.right},${rect.bottom}",
            kotlin.math.hypot(dx.toDouble(), dy.toDouble()) >= radius.toDouble())
    }

    @Test
    fun obstacleNullKeepsGeometryIdenticalToLegacy() {
        val origin = FanLayout.Point(900f, 1800f)
        val legacy = FanLayout.mainZones(ids, origin, w, h, top, r, m, leftHand = false)
        val explicit = FanLayout.mainZones(ids, origin, w, h, top, r, m, leftHand = false, obstacle = null)
        assertEquals(legacy.map { it.center }, explicit.map { it.center })
    }

    @Test
    fun portraitPanelObstaclePushesEveryActionCircleClear() {
        val origin = FanLayout.Point(540f, 1800f)
        val panel = FanLayout.Bounds(390f, 1520f, 690f, 1740f)
        val clearance = 77f
        val ids5 = listOf("folder", "detail", "speak", "reset", "edit")
        val zones = FanLayout.mainZones(ids5, origin, w, h, top, r, m, leftHand = false,
            obstacle = panel, clearance = clearance)
        assertEquals(ids5, zones.map { it.id })
        zones.forEach { assertCircleClearOfRect(it.center, clearance, panel) }
        zones.forEach {
            assertTrue(it.center.x in m..(w - m))
            assertTrue(it.center.y in (top + m)..(h - m))
        }
        for (i in zones.indices) for (j in i + 1 until zones.size) {
            assertTrue(FanLayout.distance(zones[i].center, zones[j].center) >= 2f * clearance - 0.5f ||
                FanLayout.distance(zones[i].center, zones[j].center) >= 56f)
        }
    }

    @Test
    fun landscapePanelObstaclePushesEveryActionCircleClear() {
        val bounds = FanLayout.Bounds(74f, 66f, 1148f, 654f)
        val origin = FanLayout.Point(611f, 146f)
        val panel = FanLayout.Bounds(479f, 88f, 743f, 330f)
        val clearance = 77f
        val ids5 = listOf("folder", "detail", "speak", "reset", "edit")
        val zones = FanLayout.mainZones(ids5, origin, bounds, 325f, 99f, leftHand = true,
            obstacle = panel, clearance = clearance)
        assertEquals(ids5, zones.map { it.id })
        zones.forEach { assertCircleClearOfRect(it.center, clearance, panel) }
        zones.forEach {
            assertTrue(it.center.x in (bounds.left + 99f)..(bounds.right - 99f))
            assertTrue(it.center.y in (bounds.top + 99f)..(bounds.bottom - 99f))
        }
    }

    @Test
    fun landscapeClampedPanelSqueezeClearsViaNudgeAfterExpansionCaps() {
        // dev58b spell-system-landscape-pickup measured frame: panel clamped high-left,
        // fan flipped downward; radius growth alone left 修订/笔记 61px from the panel.
        val bounds = FanLayout.Bounds(74f, 66f, 1148f, 654f)
        val origin = FanLayout.Point(447f, 146f)
        val panel = FanLayout.Bounds(120f, 294f, 414f, 482f)
        val clearance = 77f
        val ids5 = listOf("folder", "detail", "speak", "reset", "edit")
        val zones = FanLayout.mainZones(ids5, origin, bounds, 325f, 99f, leftHand = true,
            obstacle = panel, clearance = clearance)
        assertEquals(ids5, zones.map { it.id })
        zones.forEach { assertCircleClearOfRect(it.center, clearance, panel) }
        zones.forEach {
            assertTrue(it.center.x in 99f..1049f)
            assertTrue(it.center.y in 165f..555f)
        }
    }

    @Test
    fun degenerateImeSqueezedBoundsDoNotCrashNudge() {
        // dev58c crash: landscape spelling with the IME inset shrinks the safe box below
        // 2*margin, so the nudge coerceIn range was inverted (max 166 < min 187).
        val bounds = FanLayout.Bounds(74f, 88f, 1148f, 265f)
        val origin = FanLayout.Point(600f, 120f)
        val panel = FanLayout.Bounds(120f, 90f, 420f, 260f)
        val zones = FanLayout.mainZones(ids, origin, bounds, 325f, 99f, leftHand = true,
            obstacle = panel, clearance = 77f)
        assertEquals(ids, zones.map { it.id })
        zones.forEach {
            assertTrue(it.center.x >= bounds.left + 99f - 0.01f)
            assertTrue(it.center.y >= bounds.top + 99f - 0.01f)
        }
    }

    @Test
    fun obstacleCoveringWholeFanFallsBackInsideBoundsWithoutCrashing() {
        val origin = FanLayout.Point(540f, 1800f)
        val panel = FanLayout.Bounds(0f, 200f, 1080f, 2340f)
        val zones = FanLayout.mainZones(ids, origin, w, h, top, r, m, leftHand = false,
            obstacle = panel, clearance = 77f)
        assertEquals(ids, zones.map { it.id })
        zones.forEach {
            // fit clamps with float scale round-trips (same class as #187), so the
            // degenerate full-cover case may overshoot the margin box by <1e-3 px.
            assertTrue(it.center.x in (m - 0.01f)..(w - m + 0.01f))
            assertTrue(it.center.y in (top + m - 0.01f)..(h - m + 0.01f))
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

    @Test
    fun heightConstrainedFitToleratesFloatRoundTripOvershoot() {
        // 100f * (53.25f / 100f) rounds to 53.2500038f > 53.25f, so the coerceIn
        // maximum used to fall below its minimum and crash the pickup layout.
        val bounds = FanLayout.Bounds(-1000f, 0f, 1000f, 53.25f)
        val zones = FanLayout.mainZones(listOf("a", "b"), FanLayout.Point(0f, 0f),
            bounds, 100f, 0f, leftHand = true, stepDeg = 90f)
        assertEquals(listOf("a", "b"), zones.map { it.id })
        zones.forEach { z ->
            assertTrue(z.center.x in (bounds.left - 0.001f)..(bounds.right + 0.001f))
            assertTrue(z.center.y in (bounds.top - 0.001f)..(bounds.bottom + 0.001f))
        }
        assertEquals(53.25f, zones.maxOf { it.center.y } - zones.minOf { it.center.y }, 0.001f)
        assertTrue(FanLayout.distance(zones[0].center, zones[1].center) >= 56f)
    }

    @Test
    fun widthConstrainedFitToleratesFloatRoundTripOvershoot() {
        val bounds = FanLayout.Bounds(0f, -1000f, 53.25f, 1000f)
        val zones = FanLayout.mainZones(listOf("a", "b"), FanLayout.Point(0f, 0f),
            bounds, 100f, 0f, leftHand = true, stepDeg = 90f)
        assertEquals(listOf("a", "b"), zones.map { it.id })
        zones.forEach { z ->
            assertTrue(z.center.x in (bounds.left - 0.001f)..(bounds.right + 0.001f))
            assertTrue(z.center.y in (bounds.top - 0.001f)..(bounds.bottom + 0.001f))
        }
        assertEquals(53.25f, zones.maxOf { it.center.x } - zones.minOf { it.center.x }, 0.001f)
        assertTrue(FanLayout.distance(zones[0].center, zones[1].center) >= 56f)
    }
}
