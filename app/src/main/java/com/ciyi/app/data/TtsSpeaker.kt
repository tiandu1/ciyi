package com.ciyi.app.data

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ciyi.app.core.AutomaticSpeechOutcome
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import java.util.Locale

/**
 * 离线发音：只使用系统自带的 TextToSpeech 引擎，不申请网络权限。
 * 引擎缺失或英语语音数据未安装时进入 UNAVAILABLE，由调用方提示，不阻塞刷词。
 */
class TtsSpeaker(context: Context) {

    enum class Status { INIT, READY, UNAVAILABLE }

    data class UtteranceResult(val utteranceId: String, val outcome: AutomaticSpeechOutcome)

    var status by mutableStateOf(Status.INIT)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var speaking by mutableStateOf(false)
        private set

    private val completionEvents = Channel<UtteranceResult>(Channel.UNLIMITED)
    val completions = completionEvents.receiveAsFlow()
    private var engine: TextToSpeech? = null
    private var activeUtteranceId: String? = null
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
                if (utteranceId != activeUtteranceId) return
                speaking = true
            }

            override fun onDone(utteranceId: String?) {
                finish(utteranceId, AutomaticSpeechOutcome.COMPLETED)
            }

            @Suppress("OVERRIDE_DEPRECATION")
            override fun onError(utteranceId: String?) {
                finish(utteranceId, AutomaticSpeechOutcome.FAILED)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                finish(utteranceId, AutomaticSpeechOutcome.FAILED, errorCode)
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                finish(utteranceId ?: activeUtteranceId, AutomaticSpeechOutcome.INTERRUPTED)
            }
        })
        status = Status.READY
    }

    private fun finish(utteranceId: String?, outcome: AutomaticSpeechOutcome, errorCode: Int? = null) {
        if (utteranceId == null || utteranceId != activeUtteranceId) return
        activeUtteranceId = null
        speaking = false
        completionEvents.trySend(UtteranceResult(utteranceId, outcome))
        if (outcome == AutomaticSpeechOutcome.FAILED) {
            error = if (errorCode == null) "朗读失败" else "朗读失败（错误码 $errorCode）"
        }
    }

    private fun interruptActive() {
        val id = activeUtteranceId ?: return
        activeUtteranceId = null
        speaking = false
        completionEvents.trySend(UtteranceResult(id, AutomaticSpeechOutcome.INTERRUPTED))
    }

    /** 返回已交给引擎的 utterance id；失败原因可从 [error] 读取。 */
    fun speak(text: String, rate: Float): String? {
        val t = engine ?: return null
        if (status != Status.READY) return null
        interruptActive()
        t.setSpeechRate(rate.coerceIn(0.5f, 1.5f))
        val id = "ciyi-${++seq}"
        if (t.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) return null
        activeUtteranceId = id
        return id
    }

    fun stop() {
        engine?.stop()
        interruptActive()
    }

    fun shutdown() {
        engine?.stop()
        interruptActive()
        engine?.shutdown()
        engine = null
        speaking = false
        status = Status.UNAVAILABLE
    }
}
