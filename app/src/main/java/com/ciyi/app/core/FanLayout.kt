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
        stepDeg: Float = 30f
    ): List<Zone> {
        if (ids.isEmpty()) return emptyList()
        val upward = origin.y - radius >= topInset + margin
        val zones = ids.mapIndexed { i, id ->
            val deg = if (leftHand) i * stepDeg else 180f - i * stepDeg
            val signed = if (upward) deg else -deg
            Zone(id, polar(origin, radius, signed))
        }
        return fit(zones, width, height, topInset, margin)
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
    ): List<Zone> {
        if (ids.isEmpty()) return emptyList()
        val base = Math.toDegrees(kotlin.math.atan2((origin.y - anchor.y).toDouble(), (anchor.x - origin.x).toDouble())).toFloat()
        val mid = (ids.size - 1) / 2f
        val zones = ids.mapIndexed { i, id ->
            val deg = base + (i - mid) * spreadDeg
            Zone(id, polar(origin, radius, deg))
        }
        return fit(zones, width, height, topInset, margin)
    }

    fun hit(zones: List<Zone>, p: Point, hitRadius: Float): Zone? =
        zones.minByOrNull { distance(it.center, p) }?.takeIf { distance(it.center, p) <= hitRadius }

    fun distance(a: Point, b: Point): Float = hypot(a.x - b.x, a.y - b.y)

    private fun polar(origin: Point, r: Float, deg: Float): Point {
        val rad = Math.toRadians(deg.toDouble())
        return Point(origin.x + r * cos(rad).toFloat(), origin.y - r * sin(rad).toFloat())
    }

    private fun fit(zones: List<Zone>, width: Float, height: Float, topInset: Float, margin: Float): List<Zone> {
        val minX = zones.minOf { it.center.x }
        val maxX = zones.maxOf { it.center.x }
        val minY = zones.minOf { it.center.y }
        val maxY = zones.maxOf { it.center.y }
        val availableWidth = (width - 2 * margin).coerceAtLeast(0f)
        val availableHeight = (height - topInset - 2 * margin).coerceAtLeast(0f)
        val scale = minOf(1f, availableWidth / (maxX - minX).coerceAtLeast(1f),
            availableHeight / (maxY - minY).coerceAtLeast(1f))
        val left = minX.coerceIn(margin, margin + availableWidth - (maxX - minX) * scale)
        val top = minY.coerceIn(topInset + margin, topInset + margin + availableHeight - (maxY - minY) * scale)
        // 整组平移保留相邻间距，逐个贴边会把不同动作压到同一个触点。
        return zones.map { it.copy(center = Point(left + (it.center.x - minX) * scale,
            top + (it.center.y - minY) * scale)) }
    }
}
