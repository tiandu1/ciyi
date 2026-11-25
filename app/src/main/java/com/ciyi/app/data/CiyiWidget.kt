package com.ciyi.app.data

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.util.Log
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import com.ciyi.app.MainActivity
import com.ciyi.app.R
import com.ciyi.app.core.DailyGoal
import com.ciyi.app.core.RefreshCoalescer
import com.ciyi.app.ui.accentColor
import java.util.concurrent.Executors

/**
 * 2×1 桌面卡片：当前词库的待复习数与今日已复习数。
 * 数据全部来自本机数据库，不联网；刷新时机由 ViewModel 在评分、切换词库、
 * 导入/恢复后显式触发，另由系统每 30 分钟兜底更新一次。
 */
class CiyiWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pending = goAsync()
        try {
            // 广播这条路径也交给同一条队列：再起一个线程就会和应用内触发的刷新并发覆盖。
            // 交出去就结束广播，错过一轮还有下一个事件补上，摆放时的首帧由配置页自己同步渲染。
            CiyiWidget.updateAll(context)
        } finally {
            pending.finish()
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val edit = context.getSharedPreferences("ciyi_prefs", Context.MODE_PRIVATE).edit()
        appWidgetIds.forEach {
            edit.remove("widget_bank_$it").remove("widget_core_$it")
        }
        edit.apply()
    }
}

object CiyiWidget {

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "ciyi-widget").apply { isDaemon = true }
    }
    private val coalescer = RefreshCoalescer()

    /**
     * 所有挂件刷新走同一条单线程队列：评分提交后 `refreshBanks` 每轮都会叫这里，
     * 各起一个线程的话先起的后落地，桌面会退回旧的读数。后来的请求并进正在进行的那轮，跑完补一轮。
     */
    fun updateAll(context: Context) {
        val app = context.applicationContext
        if (!coalescer.request()) return
        executor.execute {
            var again = true
            while (again) {
                try {
                    renderAll(app)
                } catch (e: Exception) {
                    Log.w("CiyiWidget", "挂件刷新失败", e)
                }
                again = coalescer.finish()
            }
        }
    }

    private fun renderAll(app: Context) {
        val manager = AppWidgetManager.getInstance(app) ?: return
        val ids = manager.getAppWidgetIds(ComponentName(app, CiyiWidgetProvider::class.java))
        ids.forEach { render(app, manager, it) }
    }

    fun render(context: Context, manager: AppWidgetManager, widgetId: Int) {
        val prefs = context.getSharedPreferences("ciyi_prefs", Context.MODE_PRIVATE)
        // 放置时单独配置过的卡片优先用自己的词库，否则跟随应用内当前词库
        val bankId = if (prefs.contains("widget_bank_$widgetId")) {
            prefs.getLong("widget_bank_$widgetId", -1L)
        } else {
            prefs.getLong("current_bank", -1L)
        }
        val coreOnly = if (prefs.contains("widget_core_$widgetId")) {
            prefs.getBoolean("widget_core_$widgetId", false)
        } else {
            prefs.getBoolean("core_only", false)
        }
        val repo = if (bankId >= 0) runCatching { WordRepository(context) }.getOrNull() else null
        val boundaryHour = prefs.getInt("day_boundary_hour", DailyGoal.DEFAULT_BOUNDARY_HOUR).coerceIn(0, 23)
        val stats = repo?.let {
            runCatching { it.stats(bankId, coreOnly, boundaryHour) }.getOrNull()
        } ?: Stats()
        val bankName = repo?.let {
            runCatching { it.banks().firstOrNull { b -> b.id == bankId }?.name }.getOrNull()
        }
        val dark = isDark(context)
        val accent = runCatching {
            AccentMode.valueOf(prefs.getString("accent_mode", AccentMode.SAGE.name)!!)
        }.getOrDefault(AccentMode.SAGE)
        val views = RemoteViews(context.packageName, R.layout.ciyi_widget)
        views.setInt(
            R.id.widget_root, "setBackgroundResource",
            if (dark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light
        )
        views.setTextViewText(
            R.id.widget_stats,
            "待复习 ${stats.due} · 今日已复习 ${stats.today}"
        )
        views.setTextViewText(
            R.id.widget_sub,
            (bankName ?: "词忆") + if (coreOnly) " · 仅核心词" else ""
        )
        views.setTextColor(R.id.widget_title, accent.accentColor(dark).toArgb())
        views.setTextColor(R.id.widget_stats, if (dark) 0xFFECE9E0.toInt() else 0xFF1D1D1B.toInt())
        views.setTextColor(R.id.widget_sub, if (dark) 0xFF918B7E.toInt() else 0xFF8B857A.toInt())

        val launch = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context, 0, launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
        manager.updateAppWidget(widgetId, views)
    }

    private fun isDark(context: Context): Boolean {
        val mode = context.getSharedPreferences("ciyi_prefs", Context.MODE_PRIVATE)
            .getString("theme_mode", "SYSTEM")
        return when (mode) {
            "DARK" -> true
            "LIGHT" -> false
            else -> (context.resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
    }
}
