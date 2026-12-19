package com.ciyi.app.data

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import java.io.File

/**
 * 1.27.5 口语回忆的本地录音/回放。录音写 cacheDir 临时文件，回放后即弃；
 * 不联网、不上传、不转文字、不进备份、不写学习记录。接口化便于上层在 JVM 用假实现测试状态机。
 */
interface AudioRecorder {
    fun start(): Boolean
    /** 停止并返回时长毫秒；无有效录音返回 0。调用后临时文件就绪可回放。 */
    fun stop(): Long
    fun play(onEnded: () -> Unit): Boolean
    fun stopPlayback()
    /** 删除临时文件，释放资源。 */
    fun discard()
}

class CacheFileAudioRecorder(private val context: Context) : AudioRecorder {
    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null
    private var startedAt = 0L
    private val file: File by lazy { File(context.cacheDir, "voice_recall_tmp.m4a") }

    @Suppress("DEPRECATION")
    override fun start(): Boolean = try {
        discardQuiet()
        val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()
        rec.setAudioSource(MediaRecorder.AudioSource.MIC)
        rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        rec.setOutputFile(file.absolutePath)
        rec.prepare()
        rec.start()
        recorder = rec
        startedAt = System.currentTimeMillis()
        true
    } catch (e: Exception) {
        runCatching { rec@ recorder?.release() }
        recorder = null
        false
    }

    override fun stop(): Long {
        val rec = recorder ?: return 0
        val duration = (System.currentTimeMillis() - startedAt).coerceAtLeast(0)
        recorder = null
        return try {
            rec.stop()
            duration
        } catch (e: Exception) {
            0
        } finally {
            rec.release()
        }
    }

    override fun play(onEnded: () -> Unit): Boolean {
        if (!file.exists() || file.length() == 0L) return false
        return try {
            stopPlayback()
            val mp = MediaPlayer()
            mp.setDataSource(file.absolutePath)
            mp.setOnCompletionListener { onEnded() }
            mp.prepare()
            mp.start()
            player = mp
            true
        } catch (e: Exception) {
            runCatching { player?.release() }
            player = null
            false
        }
    }

    override fun stopPlayback() {
        player?.let { runCatching { if (it.isPlaying) it.stop(); it.release() } }
        player = null
    }

    override fun discard() {
        stopPlayback()
        recorder?.let { runCatching { it.release() } }
        recorder = null
        discardQuiet()
    }

    private fun discardQuiet() {
        runCatching { if (file.exists()) file.delete() }
    }
}
