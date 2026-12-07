package com.ciyi.app.core

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 长按拿起卡片后的扇形操作区布局。纯几何，不依赖 Android。
 * 以长按落点为圆心，朝拇指舒适方向展开；按落点自动判断左右手，不提供手动设置。
 */
object FanLayout {

    data class Point(val x: Float, val y: Float)

    data class Zone(val id: String, val center: Point)

    data class Bounds(val left: Float, val top: Float, val right: Float, val bottom: Float)

    /** 落在屏幕左 45% 用左手布局（扇面朝右上），右 45% 用右手布局（扇面朝左上），中间沿用上次。 */
    fun pickHand(x: Float, width: Float, lastLeftHand: Boolean?): Boolean = when {
        x < width * 0.45f -> true
        x > width * 0.55f -> false
        else -> lastLeftHand ?: (x < width / 2f)
    }

    /**
     * 主扇区：从水平方向起每 [stepDeg] 一个，依次抬向正上方（右手：180°→90°；左手：0°→90°）。
     * 落点离顶部不足一个半径时整扇翻到下方。
     */
    fun mainZones(
        ids: List<String>,
        origin: Point,
        width: Float,
        height: Float,
        topInset: Float,
        radius: Float,
        margin: Float,
        leftHand: Boolean,
        stepDeg: Float = 30f,
        obstacle: Bounds? = null,
        clearance: Float = 0f
    ): List<Zone> = mainZones(
        ids, origin, Bounds(0f, topInset, width, height), radius, margin, leftHand, stepDeg, obstacle, clearance
    )

    fun mainZones(
        ids: List<String>,
        origin: Point,
        bounds: Bounds,
        radius: Float,
        margin: Float,
        leftHand: Boolean,
        stepDeg: Float = 30f,
        obstacle: Bounds? = null,
        clearance: Float = 0f
    ): List<Zone> {
        if (ids.isEmpty()) return emptyList()
        var expanded = radius
        var zones = fit(fan(ids, origin, bounds, expanded, margin, leftHand, stepDeg), bounds, margin)
        if (obstacle != null && clearance > 0f) {
            for (guard in 0 until 24) {
                if (zones.none { circleHitsRect(it.center, clearance, obstacle) }) break
                if (guard < 8) {
                    expanded *= 1.15f
                    zones = fit(fan(ids, origin, bounds, expanded, margin, leftHand, stepDeg), bounds, margin)
                } else {
                    val nudged = nudgeAway(zones, clearance, obstacle, bounds, margin) ?: break
                    zones = nudged
                }
            }
        }
        return zones
    }

    // In squeezed viewports (landscape with the panel clamped against the top) radius
    // growth alone cannot clear the obstacle because fit re-clamps the fan; walk the group
    // in the direction that keeps the overlap count from rising while maximising the summed
    // circle-to-obstacle distance (strict-improvement greedy stalls on the plateau where a
    // zone slides inside the obstacle band before its distance starts growing again).
    private fun nudgeAway(
        zones: List<Zone>,
        clearance: Float,
        obstacle: Bounds,
        bounds: Bounds,
        margin: Float
    ): List<Zone>? {
        fun score(list: List<Zone>): Pair<Int, Double> = list.count {
            circleHitsRect(it.center, clearance, obstacle)
        } to list.sumOf { zone ->
            val nx = zone.center.x.coerceIn(obstacle.left, obstacle.right)
            val ny = zone.center.y.coerceIn(obstacle.top, obstacle.bottom)
            hypot((zone.center.x - nx).toDouble(), (zone.center.y - ny).toDouble())
        }
        val initial = score(zones)
        if (initial.first == 0) return null
        // IME-squeezed viewports can make the margin box degenerate (height < 2*margin);
        // pin to the lower bound like fit does instead of crashing coerceIn (#187 family).
        val minTouchX = bounds.left + margin
        val maxTouchX = (bounds.right - margin).coerceAtLeast(minTouchX)
        val minTouchY = bounds.top + margin
        val maxTouchY = (bounds.bottom - margin).coerceAtLeast(minTouchY)
        // variable step: coarse moves get the group out of the panel band, then finer
        // steps squeeze the last pixels before the margin clamp (a single coarse step
        // stalls ~6px short of the clearance at the clamp boundary).
        var best: List<Zone>? = null
        var bestSum = initial.second
        for (step in listOf(clearance / 2f, clearance / 4f, clearance / 8f, 6f)) {
            // each finer pass restarts from the best-so-far placement
            val current = best ?: zones
            val (cnt, cur) = score(current)
            for ((dx, dy) in listOf(step to 0f, -step to 0f, 0f to step, 0f to -step,
                    step to step, -step to step, step to -step, -step to -step)) {
                val shifted = current.map {
                    it.copy(center = Point((it.center.x + dx).coerceIn(minTouchX, maxTouchX),
                        (it.center.y + dy).coerceIn(minTouchY, maxTouchY)))
                }
                val (count, sum) = score(shifted)
                if (count <= cnt && sum > cur + 0.01) {
                    if (sum > bestSum) { bestSum = sum; best = shifted } else best = shifted
                    break
                }
            }
        }
        return best
    }

    private fun fan(
        ids: List<String>,
        origin: Point,
        bounds: Bounds,
        radius: Float,
        margin: Float,
        leftHand: Boolean,
        stepDeg: Float
    ): List<Zone> {
        val upward = origin.y - radius >= bounds.top + margin
        return ids.mapIndexed { i, id ->
            val deg = if (leftHand) i * stepDeg else 180f - i * stepDeg
            val signed = if (upward) deg else -deg
            Zone(id, polar(origin, radius, signed))
        }
    }

    private fun circleHitsRect(center: Point, radius: Float, rect: Bounds): Boolean {
        val nearestX = center.x.coerceIn(rect.left, rect.right)
        val nearestY = center.y.coerceIn(rect.top, rect.bottom)
        return hypot((center.x - nearestX).toDouble(), (center.y - nearestY).toDouble()) < radius.toDouble()
    }

    /** 子扇区：围绕某个主区的角度向外再展一圈。 */
    fun subZones(
        ids: List<String>,
        origin: Point,
        anchor: Point,
        width: Float,
        height: Float,
        topInset: Float,
        radius: Float,
        margin: Float,
        spreadDeg: Float = 24f
    ): List<Zone> = subZones(
        ids, origin, anchor, Bounds(0f, topInset, width, height), radius, margin, spreadDeg
    )

    fun subZones(
        ids: List<String>,
        origin: Point,
        anchor: Point,
        bounds: Bounds,
        radius: Float,
        margin: Float,
        spreadDeg: Float = 24f
    ): List<Zone> {
        if (ids.isEmpty()) return emptyList()
        val base = Math.toDegrees(kotlin.math.atan2((origin.y - anchor.y).toDouble(), (anchor.x - origin.x).toDouble())).toFloat()
        val mid = (ids.size - 1) / 2f
        val zones = ids.mapIndexed { i, id ->
            val deg = base + (i - mid) * spreadDeg
            Zone(id, polar(origin, radius, deg))
        }
        return fit(zones, bounds, margin)
    }

    fun hit(zones: List<Zone>, p: Point, hitRadius: Float): Zone? =
        zones.minByOrNull { distance(it.center, p) }?.takeIf { distance(it.center, p) <= hitRadius }

    fun distance(a: Point, b: Point): Float = hypot(a.x - b.x, a.y - b.y)

    private fun polar(origin: Point, r: Float, deg: Float): Point {
        val rad = Math.toRadians(deg.toDouble())
        return Point(origin.x + r * cos(rad).toFloat(), origin.y - r * sin(rad).toFloat())
    }

    private fun fit(zones: List<Zone>, bounds: Bounds, margin: Float): List<Zone> {
        val minX = zones.minOf { it.center.x }
        val maxX = zones.maxOf { it.center.x }
        val minY = zones.minOf { it.center.y }
        val maxY = zones.maxOf { it.center.y }
        val availableWidth = (bounds.right - bounds.left - 2 * margin).coerceAtLeast(0f)
        val availableHeight = (bounds.bottom - bounds.top - 2 * margin).coerceAtLeast(0f)
        val scale = minOf(1f, availableWidth / (maxX - minX).coerceAtLeast(1f),
            availableHeight / (maxY - minY).coerceAtLeast(1f))
        // span * (available / span) can round back above available in Float, which would
        // put the coerceIn maximum below its minimum; pin the degenerate range to the edge.
        val left = minX.coerceIn(bounds.left + margin,
            (bounds.left + margin + availableWidth - (maxX - minX) * scale)
                .coerceAtLeast(bounds.left + margin))
        val top = minY.coerceIn(bounds.top + margin,
            (bounds.top + margin + availableHeight - (maxY - minY) * scale)
                .coerceAtLeast(bounds.top + margin))
        // 整组平移保留相邻间距，逐个贴边会把不同动作压到同一个触点。
        return zones.map { it.copy(center = Point(left + (it.center.x - minX) * scale,
            top + (it.center.y - minY) * scale)) }
    }
}
