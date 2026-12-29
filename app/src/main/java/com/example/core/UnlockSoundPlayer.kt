package com.example.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import androidx.core.net.toUri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Plays a user-selected audio file on successful unlock for 5, 10, or 30 seconds.
 * Stays quiet when the phone is on silent or vibrate, and stops immediately if:
 * - the user leaves the unlocked app
 * - the screen turns off or "Lock now" is tapped
 * - an incoming or active phone/VoIP call starts (via AudioManager mode & focus)
 * - the ringer is switched to silent or vibrate mid-playback
 */
object UnlockSoundPlayer {
    enum class PlayResult {
        STARTED,
        DISABLED_OR_EMPTY,
        MUTED_BY_RINGER,
        BLOCKED_BY_CALL,
        ERROR
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var mediaPlayer: MediaPlayer? = null
    private var stopJob: Job? = null
    private var focusRequest: AudioFocusRequest? = null
    private var ringerReceiver: BroadcastReceiver? = null
    private var modeChangedListener: Any? = null
    private var appContextRef: Context? = null

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change == AudioManager.AUDIOFOCUS_LOSS ||
            change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT ||
            change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK
        ) {
            appContextRef?.let { stop(it) }
        }
    }

    fun playIfAllowed(
        context: Context,
        uriString: String?,
        durationSeconds: Int,
        enabled: Boolean,
        volumePercent: Int = 80,
        randomStart: Boolean = false,
        ignoreEnabledToggle: Boolean = false
    ): PlayResult {
        val appContext = context.applicationContext
        appContextRef = appContext
        stop(appContext)

        if (!ignoreEnabledToggle && !enabled) return PlayResult.DISABLED_OR_EMPTY
        if (uriString.isNullOrBlank()) return PlayResult.DISABLED_OR_EMPTY

        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        // Stay completely quiet when phone is on silent or vibrate
        if (audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL) {
            return PlayResult.MUTED_BY_RINGER
        }

        // Do not play during ringing, cellular call, or VoIP call
        if (isCallAudioMode(audioManager.mode)) {
            return PlayResult.BLOCKED_BY_CALL
        }

        val uri = runCatching { uriString.toUri() }.getOrNull() ?: return PlayResult.ERROR
        val clampedDurationSec = if (durationSeconds == 5 || durationSeconds == 10 || durationSeconds == 30) {
            durationSeconds
        } else {
            10
        }
        val baseVolume = (volumePercent.coerceIn(10, 100)) / 100f

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        val focusGranted = requestAudioFocus(audioManager, attrs)
        if (!focusGranted) return PlayResult.BLOCKED_BY_CALL

        return try {
            val player = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(appContext, uri)
                isLooping = false
                setVolume(baseVolume, baseVolume)
                setOnCompletionListener { stop(appContext) }
                setOnErrorListener { _, _, _ ->
                    stop(appContext)
                    true
                }
                prepare()
                if (randomStart) {
                    val clipMs = clampedDurationSec * 1000
                    val trackMs = duration
                    if (trackMs > clipMs + 2_000) {
                        val maxStart = (trackMs - clipMs).coerceAtLeast(1)
                        val offset = kotlin.random.Random.nextInt(0, maxStart)
                        runCatching { seekTo(offset) }
                    }
                }
                start()
            }
            mediaPlayer = player
            _isPlaying.value = true
            registerDynamicMonitors(appContext, audioManager)
            scheduleAutoStop(appContext, clampedDurationSec, baseVolume)
            PlayResult.STARTED
        } catch (_: Exception) {
            stop(appContext)
            PlayResult.ERROR
        }
    }

    fun stop(context: Context? = appContextRef) {
        stopJob?.cancel()
        stopJob = null

        val player = mediaPlayer
        mediaPlayer = null
        if (player != null) {
            runCatching {
                if (player.isPlaying) player.stop()
            }
            runCatching { player.release() }
        }

        val ctx = context?.applicationContext ?: appContextRef
        if (ctx != null) {
            val audioManager = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            abandonAudioFocus(audioManager)
            unregisterDynamicMonitors(ctx, audioManager)
        }
        _isPlaying.value = false
    }

    private fun scheduleAutoStop(appContext: Context, durationSeconds: Int, baseVolume: Float) {
        val totalMs = durationSeconds * 1000L
        val fadeMs = 450L
        stopJob = scope.launch {
            if (totalMs > fadeMs) {
                delay(totalMs - fadeMs)
                val player = mediaPlayer ?: return@launch
                val steps = 9
                val stepDelay = fadeMs / steps
                for (i in steps downTo 1) {
                    val vol = baseVolume * (i.toFloat() / steps.toFloat())
                    runCatching { player.setVolume(vol, vol) }
                    delay(stepDelay)
                }
            } else {
                delay(totalMs)
            }
            stop(appContext)
        }
    }

    private fun requestAudioFocus(audioManager: AudioManager, attrs: AudioAttributes): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attrs)
                .setAcceptsDelayedFocusGain(false)
                .setOnAudioFocusChangeListener(focusChangeListener)
                .build()
            focusRequest = request
            audioManager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                focusChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
            ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    private fun abandonAudioFocus(audioManager: AudioManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { runCatching { audioManager.abandonAudioFocusRequest(it) } }
            focusRequest = null
        } else {
            @Suppress("DEPRECATION")
            runCatching { audioManager.abandonAudioFocus(focusChangeListener) }
        }
    }

    private fun registerDynamicMonitors(appContext: Context, audioManager: AudioManager) {
        if (ringerReceiver == null) {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    if (intent?.action == AudioManager.RINGER_MODE_CHANGED_ACTION) {
                        val mode = intent.getIntExtra(
                            AudioManager.EXTRA_RINGER_MODE,
                            AudioManager.RINGER_MODE_NORMAL
                        )
                        if (mode != AudioManager.RINGER_MODE_NORMAL) {
                            stop(appContext)
                        }
                    }
                }
            }
            val filter = IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    appContext.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
                } else {
                    appContext.registerReceiver(receiver, filter)
                }
                ringerReceiver = receiver
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && modeChangedListener == null) {
            val listener = AudioManager.OnModeChangedListener { mode ->
                if (isCallAudioMode(mode)) {
                    stop(appContext)
                }
            }
            runCatching {
                audioManager.addOnModeChangedListener(appContext.mainExecutor, listener)
                modeChangedListener = listener
            }
        }
    }

    private fun unregisterDynamicMonitors(appContext: Context, audioManager: AudioManager) {
        ringerReceiver?.let {
            runCatching { appContext.unregisterReceiver(it) }
            ringerReceiver = null
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (modeChangedListener as? AudioManager.OnModeChangedListener)?.let {
                runCatching { audioManager.removeOnModeChangedListener(it) }
            }
            modeChangedListener = null
        }
    }

    private fun isCallAudioMode(mode: Int): Boolean {
        return mode == AudioManager.MODE_RINGTONE ||
            mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION
    }
}
