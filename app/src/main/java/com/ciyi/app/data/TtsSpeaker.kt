package com.ciyi.app.data

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/**
 * 离线发音：只使用系统自带的 TextToSpeech 引擎，不申请网络权限。
 * 引擎缺失或英语语音数据未安装时进入 UNAVAILABLE，由调用方提示，不阻塞刷词。
 */
class TtsSpeaker(context: Context) {

    enum class Status { INIT, READY, UNAVAILABLE }

    var status by mutableStateOf(Status.INIT)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var speaking by mutableStateOf(false)
        private set

    private var engine: TextToSpeech? = null
    private var seq = 0

    init {
        engine = runCatching {
            TextToSpeech(context.applicationContext) { code -> onInit(code) }
        }.getOrNull()
        if (engine == null) {
            status = Status.UNAVAILABLE
            error = "系统未提供语音引擎"
        }
    }

    private fun onInit(code: Int) {
        if (code != TextToSpeech.SUCCESS) {
            status = Status.UNAVAILABLE
            error = "语音引擎初始化失败"
            return
        }
        val t = engine ?: return
        var result = TextToSpeech.LANG_NOT_SUPPORTED
        for (locale in listOf(Locale.US, Locale.UK, Locale.ENGLISH)) {
            result = t.setLanguage(locale)
            if (result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED) break
        }
        if (result == TextToSpeech.LANG_MISSING_DATA) {
            status = Status.UNAVAILABLE
            error = "缺少英语语音数据，请在系统语音设置中安装"
            return
        }
        if (result == TextToSpeech.LANG_NOT_SUPPORTED) {
            status = Status.UNAVAILABLE
            error = "语音引擎不支持英语"
            return
        }
        t.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                speaking = true
            }

            override fun onDone(utteranceId: String?) {
                speaking = false
            }

            @Suppress("OVERRIDE_DEPRECATION")
            override fun onError(utteranceId: String?) {
                speaking = false
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                speaking = false
                error = "朗读失败（错误码 $errorCode）"
            }
        })
        status = Status.READY
    }

    /** 返回是否成功交给引擎；失败原因可从 [error] 读取。 */
    fun speak(text: String, rate: Float): Boolean {
        val t = engine ?: return false
        if (status != Status.READY) return false
        t.setSpeechRate(rate.coerceIn(0.5f, 1.5f))
        val id = "ciyi-${++seq}"
        return t.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) == TextToSpeech.SUCCESS
    }

    fun stop() {
        engine?.stop()
        speaking = false
    }

    fun shutdown() {
        engine?.stop()
        engine?.shutdown()
        engine = null
        speaking = false
        status = Status.UNAVAILABLE
    }
}
