package com.ciyi.app.data

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ciyi.app.ui.CiyiAccent
import com.ciyi.app.ui.CiyiBg
import com.ciyi.app.ui.CiyiHairline
import com.ciyi.app.ui.CiyiInk
import com.ciyi.app.ui.CiyiInkSoft
import com.ciyi.app.ui.CiyiMuted
import com.ciyi.app.ui.CiyiSurface
import com.ciyi.app.ui.CiyiTheme
import com.ciyi.app.ui.resolveDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 小组件放置前的配置页：为这一个卡片单独选择词库与「仅核心词」。
 * 选择保存在 widget_bank_<id> / widget_core_<id>，不影响应用内当前词库。
 */
class CiyiWidgetConfigureActivity : ComponentActivity() {

    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finishCanceled()
            return
        }
        setResult(Activity.RESULT_CANCELED, cancelIntent())
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = finishCanceled()
        })
        enableEdgeToEdge()
        val prefs = getSharedPreferences("ciyi_prefs", Context.MODE_PRIVATE)
        val mode = runCatching {
            ThemeMode.valueOf(prefs.getString("theme_mode", ThemeMode.SYSTEM.name)!!)
        }.getOrDefault(ThemeMode.SYSTEM)
        setContent {
            CiyiTheme(mode) {
                ConfigureScreen(
                    initialBankId = prefs.getLong("current_bank", -1L),
                    initialCore = prefs.getBoolean("core_only", false),
                    onCancel = { finishCanceled() },
                    onConfirm = { bankId, core -> confirm(bankId, core) }
                )
            }
        }
    }

    private fun cancelIntent(): Intent =
        Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)

    private fun finishCanceled() {
        setResult(Activity.RESULT_CANCELED, cancelIntent())
        finish()
    }

    private fun confirm(bankId: Long, core: Boolean) {
        getSharedPreferences("ciyi_prefs", Context.MODE_PRIVATE).edit()
            .putLong("widget_bank_$widgetId", bankId)
            .putBoolean("widget_core_$widgetId", core)
            .apply()
        val manager = AppWidgetManager.getInstance(this)
        if (manager != null) CiyiWidget.render(this, manager, widgetId)
        setResult(Activity.RESULT_OK, cancelIntent())
        finish()
    }
}

@Composable
private fun ConfigureScreen(
    initialBankId: Long,
    initialCore: Boolean,
    onCancel: () -> Unit,
    onConfirm: (Long, Boolean) -> Unit
) {
    var banks by remember { mutableStateOf<List<BankInfo>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var selected by remember { mutableLongStateOf(initialBankId) }
    var core by remember { mutableStateOf(initialCore) }
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) {
        banks = withContext(Dispatchers.IO) {
            runCatching { WordRepository(context).banks() }.getOrDefault(emptyList())
        }
        if (banks.none { it.id == selected }) selected = banks.firstOrNull()?.id ?: -1L
        loaded = true
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(CiyiBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(Modifier.padding(horizontal = 22.dp, vertical = 18.dp)) {
            Text("小组件设置", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = CiyiInk)
            Spacer(Modifier.height(4.dp))
            Text(
                "为这张桌面卡片选择词库；不影响应用内的当前词库。",
                fontSize = 11.5.sp,
                lineHeight = 17.sp,
                color = CiyiMuted
            )
        }
        HorizontalDivider(thickness = 0.8.dp, color = CiyiHairline.copy(alpha = 0.7f))
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 10.dp)
        ) {
            if (!loaded) {
                Text("载入词库…", fontSize = 12.sp, color = CiyiMuted)
            } else if (banks.isEmpty()) {
                Text("还没有词库，请先在应用内导入。", fontSize = 12.sp, color = CiyiMuted)
            } else {
                banks.forEach { bank ->
                    val isSel = bank.id == selected
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSel) CiyiAccent.copy(alpha = 0.10f) else CiyiSurface)
                            .clickable { selected = bank.id }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                bank.name,
                                fontSize = 14.5.sp,
                                color = if (isSel) CiyiAccent else CiyiInk
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "${bank.total} 词 · 核心 ${bank.coreTotal} · 待复习 ${bank.due}",
                                fontSize = 10.5.sp,
                                color = CiyiMuted
                            )
                        }
                        Box(
                            Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(if (isSel) CiyiAccent else CiyiHairline)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("只显示核心词", fontSize = 14.sp, color = CiyiInkSoft)
                        Text("待复习与今日统计只算高频核心词", fontSize = 10.sp, color = CiyiMuted)
                    }
                    Switch(
                        checked = core,
                        onCheckedChange = { core = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CiyiBg,
                            checkedTrackColor = CiyiAccent
                        )
                    )
                }
            }
        }
        HorizontalDivider(thickness = 0.8.dp, color = CiyiHairline.copy(alpha = 0.7f))
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onCancel) {
                Text("取消", fontSize = 14.sp, color = CiyiInkSoft)
            }
            Spacer(Modifier.weight(1f))
            val enabled = loaded && selected >= 0
            Box(
                Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (enabled) CiyiAccent else CiyiHairline.copy(alpha = 0.7f))
                    .clickable(enabled = enabled) { onConfirm(selected, core) }
                    .padding(horizontal = 24.dp, vertical = 11.dp)
            ) {
                Text("放置卡片", fontSize = 13.5.sp, color = if (enabled) CiyiBg else CiyiMuted)
            }
        }
    }
}