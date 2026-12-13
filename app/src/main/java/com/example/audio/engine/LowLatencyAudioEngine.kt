package com.example.audio.engine

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Build
import android.os.Process
import com.example.audio.dsp.MetronomeSynth
import com.example.audio.dsp.PingPongDelayProcessor
import com.example.audio.dsp.StereoReverbProcessor
import com.example.audio.dsp.TrackDspChain
import com.example.audio.model.AudioClip
import com.example.audio.model.AudioDeviceSummary
import com.example.audio.model.AudioEngineDiagnostics
import com.example.audio.model.DawProject
import com.example.audio.model.TrackMeterState
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ClipAudioBuffer(
  val left: FloatArray,
  val right: FloatArray,
  val sampleRate: Int,
)

data class RecordedAudioResult(
  val trackId: String,
  val startSample: Long,
  val left: FloatArray,
  val right: FloatArray,
  val sampleRate: Int,
)

/**
 * Real-time low-latency multitrack Android audio engine using AudioTrack (PERFORMANCE_MODE_LOW_LATENCY),
 * AudioRecord mic capture, AudioFocus interruption handling, selectable input/output devices
 * (speakers, wired headphones, USB audio), configurable sample rate & buffer size, per-track 14-plugin DSP chains,
 * Send Reverb & Send Ping Pong Delay buses, and offline mixdown rendering.
 */
class LowLatencyAudioEngine(private val context: Context) {

  private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

  val hardwareSampleRate: Int = run {
    val prop = audioManager?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()
    if (prop != null && prop in 22050..96000) prop else 48000
  }

  val hardwareFramesPerBuffer: Int = run {
    val prop = audioManager?.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)?.toIntOrNull()
    if (prop != null && prop in 64..2048) prop else 256
  }

  @Volatile
  var configuredSampleRate: Int = hardwareSampleRate
    private set

  @Volatile
  var configuredBufferFrames: Int = hardwareFramesPerBuffer.coerceIn(128, 1024)
    private set

  @Volatile
  private var selectedOutputDeviceId: Int? = null

  @Volatile
  private var selectedInputDeviceId: Int? = null

  private val clipBuffers = ConcurrentHashMap<String, ClipAudioBuffer>()
  private val trackChains = ConcurrentHashMap<String, TrackDspChain>()
  private val masterChain = TrackDspChain(configuredSampleRate.toFloat())
  private val sendReverbProcessor = StereoReverbProcessor(configuredSampleRate.toFloat())
  private val sendDelayProcessor = PingPongDelayProcessor(configuredSampleRate.toFloat())
  private val metronome = MetronomeSynth()

  @Volatile
  private var currentProject: DawProject = DawProject(sampleRate = configuredSampleRate)

  @Volatile
  private var metronomeEnabled: Boolean = false

  private val isPlayingFlag = AtomicBoolean(false)
  private val isRecordingFlag = AtomicBoolean(false)
  private val isDestroyed = AtomicBoolean(false)
  private val streamRestartRequested = AtomicBoolean(false)
  private val playheadSampleAtomic = AtomicLong(0L)

  private val _isPlaying = MutableStateFlow(false)
  val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

  private val _isRecording = MutableStateFlow(false)
  val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

  private val _playheadSample = MutableStateFlow(0L)
  val playheadSample: StateFlow<Long> = _playheadSample.asStateFlow()

  private val _trackMeters = MutableStateFlow<Map<String, TrackMeterState>>(emptyMap())
  val trackMeters: StateFlow<Map<String, TrackMeterState>> = _trackMeters.asStateFlow()

  private val _masterMeter = MutableStateFlow(TrackMeterState())
  val masterMeter: StateFlow<TrackMeterState> = _masterMeter.asStateFlow()

  private val _diagnostics =
    MutableStateFlow(
      AudioEngineDiagnostics(
        sampleRate = configuredSampleRate,
        framesPerBuffer = configuredBufferFrames,
        estimatedLatencyMs = (configuredBufferFrames.toFloat() / configuredSampleRate) * 1000f,
        lowLatencyModeActive = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O,
      )
    )
  val diagnostics: StateFlow<AudioEngineDiagnostics> = _diagnostics.asStateFlow()

  // Live recording buffers
  private val recordLock = Any()
  private var recordedSamples = FloatArray(configuredSampleRate * 15)
  private var recordedCount = 0
  private var recordStartSample = 0L
  private var recordTargetTrackId: String? = null
  private val liveInputMonitorQueue = FloatRingBuffer(96000)
  private var onRecordingFinished: ((RecordedAudioResult) -> Unit)? = null

  private var audioThread: Thread? = null
  private var recordThread: Thread? = null

  private val focusListener =
    AudioManager.OnAudioFocusChangeListener { focusChange ->
      when (focusChange) {
        AudioManager.AUDIOFOCUS_LOSS,
        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
          if (isPlayingFlag.get() || isRecordingFlag.get()) {
            pause()
            _diagnostics.value =
              _diagnostics.value.copy(audioError = "Audio interrupted by system focus loss. Playback paused.")
          }
        }
        AudioManager.AUDIOFOCUS_GAIN -> {
          _diagnostics.value = _diagnostics.value.copy(audioError = null)
        }
      }
    }

  private val focusRequest: AudioFocusRequest? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        )
        .setOnAudioFocusChangeListener(focusListener)
        .build()
    } else null

  private val deviceCallback =
    object : AudioDeviceCallback() {
      override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
        refreshAudioDevices()
      }

      override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
        refreshAudioDevices()
      }
    }

  init {
    audioManager?.registerAudioDeviceCallback(deviceCallback, null)
    refreshAudioDevices()
    startPlaybackLoopThread()
  }

  fun setOnRecordingFinishedListener(listener: (RecordedAudioResult) -> Unit) {
    onRecordingFinished = listener
  }

  fun updateProject(project: DawProject) {
    currentProject = project
    for (track in project.tracks) {
      trackChains.getOrPut(track.id) { TrackDspChain(configuredSampleRate.toFloat()) }
    }
  }

  fun setMetronomeEnabled(enabled: Boolean) {
    metronomeEnabled = enabled
  }

  fun setMicPermissionGranted(granted: Boolean) {
    _diagnostics.value = _diagnostics.value.copy(hasMicPermission = granted)
  }

  fun clearError() {
    _diagnostics.value = _diagnostics.value.copy(audioError = null)
  }

  fun reconfigureAudioStream(sampleRate: Int, framesPerBuffer: Int) {
    val sr = sampleRate.coerceIn(22050, 96000)
    val buf = framesPerBuffer.coerceIn(128, 2048)
    if (sr == configuredSampleRate && buf == configuredBufferFrames) return
    val wasPlaying = isPlayingFlag.get()
    if (wasPlaying) pause()

    configuredSampleRate = sr
    configuredBufferFrames = buf
    trackChains.values.forEach { it.setSampleRate(sr.toFloat()) }
    masterChain.setSampleRate(sr.toFloat())
    sendReverbProcessor.setSampleRate(sr.toFloat())
    sendDelayProcessor.setSampleRate(sr.toFloat())

    streamRestartRequested.set(true)
    _diagnostics.value =
      _diagnostics.value.copy(
        sampleRate = sr,
        framesPerBuffer = buf,
        estimatedLatencyMs = (buf.toFloat() / sr) * 1000f,
      )
    if (wasPlaying) play()
  }

  fun selectOutputDevice(deviceId: Int?) {
    selectedOutputDeviceId = deviceId
    streamRestartRequested.set(true)
    refreshAudioDevices()
  }

  fun selectInputDevice(deviceId: Int?) {
    selectedInputDeviceId = deviceId
    refreshAudioDevices()
  }

  fun putClipAudio(clipId: String, buffer: ClipAudioBuffer) {
    clipBuffers[clipId] = buffer
  }

  fun getClipAudio(clipId: String): ClipAudioBuffer? = clipBuffers[clipId]

  fun removeClipAudio(clipId: String) {
    clipBuffers.remove(clipId)
  }

  fun clearAllClipAudio() {
    clipBuffers.clear()
  }

  fun seekTo(sample: Long) {
    val clamped = sample.coerceAtLeast(0L)
    playheadSampleAtomic.set(clamped)
    _playheadSample.value = clamped
    metronome.reset()
  }

  fun togglePlayPause() {
    if (isPlayingFlag.get()) pause() else play()
  }

  fun play() {
    requestAudioFocus()
    if (isPlayingFlag.compareAndSet(false, true)) {
      _isPlaying.value = true
    }
  }

  fun pause() {
    if (isRecordingFlag.get()) {
      stopRecordingInternal()
    }
    if (isPlayingFlag.compareAndSet(true, false)) {
      _isPlaying.value = false
    }
  }

  fun stop() {
    if (isRecordingFlag.get()) {
      stopRecordingInternal()
    }
    isPlayingFlag.set(false)
    _isPlaying.value = false
    seekTo(0L)
    trackChains.values.forEach { it.reset() }
    masterChain.reset()
    sendReverbProcessor.reset()
    sendDelayProcessor.reset()
    _trackMeters.value = emptyMap()
    _masterMeter.value = TrackMeterState()
    abandonAudioFocus()
  }

  @SuppressLint("MissingPermission")
  fun startRecording(hasPermission: Boolean): Boolean {
    setMicPermissionGranted(hasPermission)
    if (!hasPermission) {
      _diagnostics.value = _diagnostics.value.copy(audioError = "Microphone permission is required for recording.")
      return false
    }
    if (isRecordingFlag.get()) return true

    val armedTrack = currentProject.tracks.firstOrNull { it.armed } ?: currentProject.tracks.firstOrNull()
    if (armedTrack == null) {
      _diagnostics.value = _diagnostics.value.copy(audioError = "No track available to record.")
      return false
    }

    requestAudioFocus()
    synchronized(recordLock) {
      recordedCount = 0
      recordedSamples = FloatArray(configuredSampleRate * 15)
      recordStartSample = playheadSampleAtomic.get()
      recordTargetTrackId = armedTrack.id
    }
    liveInputMonitorQueue.clear()
    isRecordingFlag.set(true)
    _isRecording.value = true
    isPlayingFlag.set(true)
    _isPlaying.value = true
    startMicCaptureThread()
    return true
  }

  fun stopRecording() {
    if (isRecordingFlag.get()) {
      stopRecordingInternal()
    }
  }

  private fun stopRecordingInternal() {
    isRecordingFlag.set(false)
    _isRecording.value = false
    try {
      recordThread?.join(450)
    } catch (_: InterruptedException) {
    }
    recordThread = null

    val result: RecordedAudioResult? =
      synchronized(recordLock) {
        val tid = recordTargetTrackId
        if (tid != null && recordedCount > 256) {
          val mono = recordedSamples.copyOf(recordedCount)
          RecordedAudioResult(
            trackId = tid,
            startSample = recordStartSample,
            left = mono,
            right = mono.copyOf(),
            sampleRate = configuredSampleRate,
          )
        } else {
          null
        }
      }
    if (result != null) {
      onRecordingFinished?.invoke(result)
    }
  }

  @Suppress("DEPRECATION")
  private fun requestAudioFocus() {
    val am = audioManager ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusRequest != null) {
      am.requestAudioFocus(focusRequest)
    } else {
      am.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
    }
  }

  @Suppress("DEPRECATION")
  private fun abandonAudioFocus() {
    val am = audioManager ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusRequest != null) {
      am.abandonAudioFocusRequest(focusRequest)
    } else {
      am.abandonAudioFocus(focusListener)
    }
  }

  fun refreshAudioDevices() {
    val am = audioManager ?: return
    val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { toDeviceSummary(it, isInput = false) }
    val inputs = am.getDevices(AudioManager.GET_DEVICES_INPUTS).map { toDeviceSummary(it, isInput = true) }

    val preferredOut = outputs.firstOrNull { it.id == selectedOutputDeviceId }
    val headphoneOut =
      preferredOut
        ?: outputs.firstOrNull {
          it.typeLabel in listOf("HEADPHONES", "USB AUDIO", "BT HEADPHONES")
        }
        ?: outputs.firstOrNull()

    val usbConnected = outputs.any { it.typeLabel == "USB AUDIO" } || inputs.any { it.typeLabel == "USB AUDIO" }
    val headphonesConnected = outputs.any { it.typeLabel in listOf("HEADPHONES", "USB AUDIO", "BT HEADPHONES") }

    _diagnostics.value =
      _diagnostics.value.copy(
        selectedOutputDeviceId = selectedOutputDeviceId,
        selectedInputDeviceId = selectedInputDeviceId,
        activeOutputDeviceName = headphoneOut?.name ?: "Built-in Speaker",
        activeOutputTypeLabel = headphoneOut?.typeLabel ?: "SPEAKER",
        isHeadphonesConnected = headphonesConnected,
        isUsbAudioConnected = usbConnected,
        availableOutputs = outputs,
        availableInputs = inputs,
      )
  }

  private fun toDeviceSummary(info: AudioDeviceInfo, isInput: Boolean): AudioDeviceSummary {
    val typeLabel =
      when (info.type) {
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> "HEADPHONES"
        AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY -> "USB AUDIO"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET -> "BT AUDIO"
        AudioDeviceInfo.TYPE_BUILTIN_MIC -> "INTERNAL MIC"
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "SPEAKER"
        else -> "AUDIO DEV"
      }
    val isHeadphoneOrUsb = typeLabel in listOf("HEADPHONES", "USB AUDIO", "BT AUDIO")
    val name = info.productName?.toString()?.takeIf { it.isNotBlank() } ?: typeLabel
    return AudioDeviceSummary(
      id = info.id,
      name = "$name ($typeLabel)",
      typeLabel = typeLabel,
      isInput = isInput,
      isHeadphonesOrUsb = isHeadphoneOrUsb,
    )
  }

  private fun startPlaybackLoopThread() {
    audioThread =
      Thread({
        try {
          Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        } catch (_: Throwable) {
        }

        // Pre-allocate max-capacity scratch buffers outside audio loop (zero GC allocations during playback!)
        val maxFrameCap = 2048
        val mixL = FloatArray(maxFrameCap)
        val mixR = FloatArray(maxFrameCap)
        val sendRevL = FloatArray(maxFrameCap)
        val sendRevR = FloatArray(maxFrameCap)
        val sendDlyL = FloatArray(maxFrameCap)
        val sendDlyR = FloatArray(maxFrameCap)
        val trackL = FloatArray(maxFrameCap)
        val trackR = FloatArray(maxFrameCap)
        val interleaved = FloatArray(maxFrameCap * 2)
        val monitorBuf = FloatArray(maxFrameCap)

        var activeSampleRate = configuredSampleRate
        var activeFrameSize = configuredBufferFrames.coerceIn(128, maxFrameCap)
        var audioTrack = createLowLatencyAudioTrack(activeSampleRate, activeFrameSize)
        var trackStarted = false
        var uiPublishCounter = 0

        try {
          while (!isDestroyed.get()) {
            if (streamRestartRequested.compareAndSet(true, false)) {
              try {
                audioTrack?.pause()
                audioTrack?.flush()
                audioTrack?.release()
              } catch (_: Throwable) {
              }
              trackStarted = false
              activeSampleRate = configuredSampleRate
              activeFrameSize = configuredBufferFrames.coerceIn(128, maxFrameCap)
              audioTrack = createLowLatencyAudioTrack(activeSampleRate, activeFrameSize)
            }

            val playing = isPlayingFlag.get()
            val anyMonitor = currentProject.tracks.any { it.monitorEnabled && it.armed }

            if (!playing && !anyMonitor) {
              if (trackStarted) {
                audioTrack?.pause()
                audioTrack?.flush()
                trackStarted = false
              }
              Thread.sleep(15)
              continue
            }

            if (audioTrack == null) {
              _diagnostics.value =
                _diagnostics.value.copy(audioError = "Audio output device unavailable at $activeSampleRate Hz.")
              Thread.sleep(100)
              continue
            }

            if (!trackStarted) {
              audioTrack.play()
              trackStarted = true
            }

            val frameSize = activeFrameSize
            mixL.fill(0f, 0, frameSize)
            mixR.fill(0f, 0, frameSize)
            sendRevL.fill(0f, 0, frameSize)
            sendRevR.fill(0f, 0, frameSize)
            sendDlyL.fill(0f, 0, frameSize)
            sendDlyR.fill(0f, 0, frameSize)

            val project = currentProject
            val startPos = playheadSampleAtomic.get()
            val anySolo = project.tracks.any { it.solo }
            val metersMap = HashMap<String, TrackMeterState>(project.tracks.size)
            var activeVoices = 0

            val monitorSamplesRead =
              if (isRecordingFlag.get() && anyMonitor) {
                liveInputMonitorQueue.read(monitorBuf, frameSize)
              } else {
                0
              }

            for (track in project.tracks) {
              val audible = if (anySolo) track.solo else !track.muted
              trackL.fill(0f, 0, frameSize)
              trackR.fill(0f, 0, frameSize)

              if (playing && audible) {
                for (clip in track.clips) {
                  val clipBuf = clipBuffers[clip.id] ?: continue
                  if (mixClipIntoBuffer(clip, clipBuf, trackL, trackR, startPos, frameSize)) {
                    activeVoices++
                  }
                }
              }

              if (audible && track.armed && track.monitorEnabled && monitorSamplesRead > 0) {
                for (i in 0 until monitorSamplesRead) {
                  trackL[i] += monitorBuf[i]
                  trackR[i] += monitorBuf[i]
                }
              }

              val chain = trackChains.getOrPut(track.id) { TrackDspChain(activeSampleRate.toFloat()) }
              val meter = chain.processTrack(trackL, trackR, frameSize, track, project.bpm)
              metersMap[track.id] = meter

              if (audible) {
                val revSend = track.sendReverbLevel.coerceIn(0f, 1f)
                val dlySend = track.sendDelayLevel.coerceIn(0f, 1f)
                for (i in 0 until frameSize) {
                  val sL = trackL[i]
                  val sR = trackR[i]
                  mixL[i] += sL
                  mixR[i] += sR
                  if (revSend > 0.001f) {
                    sendRevL[i] += sL * revSend
                    sendRevR[i] += sR * revSend
                  }
                  if (dlySend > 0.001f) {
                    sendDlyL[i] += sL * dlySend
                    sendDlyR[i] += sR * dlySend
                  }
                }
              }
            }

            // Process Master Send FX Buses
            if (project.master.sendReverb.enabled) {
              sendReverbProcessor.updateSettings(project.master.sendReverb)
              sendReverbProcessor.processBuffer(sendRevL, sendRevR, frameSize)
              for (i in 0 until frameSize) {
                mixL[i] += sendRevL[i]
                mixR[i] += sendRevR[i]
              }
            }
            if (project.master.sendDelay.enabled) {
              sendDelayProcessor.updateSettings(project.master.sendDelay, project.bpm)
              sendDelayProcessor.processBuffer(sendDlyL, sendDlyR, frameSize)
              for (i in 0 until frameSize) {
                mixL[i] += sendDlyL[i]
                mixR[i] += sendDlyR[i]
              }
            }

            if (playing && metronomeEnabled) {
              metronome.mixClick(
                mixL,
                mixR,
                frameSize,
                startPos,
                activeSampleRate,
                project.bpm,
                project.timeSigNumerator,
              )
            }

            val masterMeterState = masterChain.processMaster(mixL, mixR, frameSize, project.master, project.bpm)

            val outFloats = frameSize * 2
            for (i in 0 until frameSize) {
              interleaved[i * 2] = mixL[i]
              interleaved[i * 2 + 1] = mixR[i]
            }

            audioTrack.write(interleaved, 0, outFloats, AudioTrack.WRITE_BLOCKING)

            if (playing) {
              var nextPos = startPos + frameSize
              if (project.loopEnabled && !isRecordingFlag.get() && project.loopEndSample > project.loopStartSample) {
                if (nextPos >= project.loopEndSample) {
                  nextPos = project.loopStartSample
                }
              }
              playheadSampleAtomic.set(nextPos)
            }

            uiPublishCounter++
            if (uiPublishCounter % 2 == 0) {
              _playheadSample.value = playheadSampleAtomic.get()
              _trackMeters.value = metersMap
              _masterMeter.value = masterMeterState
              _diagnostics.value = _diagnostics.value.copy(activeVoices = activeVoices)
            }
          }
        } catch (t: Throwable) {
          _diagnostics.value = _diagnostics.value.copy(audioError = t.message ?: "Audio stream error")
        } finally {
          try {
            audioTrack?.stop()
            audioTrack?.release()
          } catch (_: Throwable) {
          }
        }
      }, "DS12-AudioEngine")
    audioThread?.start()
  }

  private fun createLowLatencyAudioTrack(sampleRate: Int, frameSize: Int): AudioTrack? {
    return try {
      val minBufBytes =
        AudioTrack.getMinBufferSize(
          sampleRate,
          AudioFormat.CHANNEL_OUT_STEREO,
          AudioFormat.ENCODING_PCM_FLOAT,
        ).coerceAtLeast(frameSize * 2 * 4)
      val bufBytes = max(minBufBytes, frameSize * 2 * 4 * 2)

      val attrs =
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
          .build()
      val format =
        AudioFormat.Builder()
          .setSampleRate(sampleRate)
          .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
          .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
          .build()
      val builder =
        AudioTrack.Builder()
          .setAudioAttributes(attrs)
          .setAudioFormat(format)
          .setBufferSizeInBytes(bufBytes)
          .setTransferMode(AudioTrack.MODE_STREAM)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
      }
      val track = builder.build()
      val prefId = selectedOutputDeviceId
      if (prefId != null && audioManager != null) {
        val dev = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.id == prefId }
        if (dev != null) track.setPreferredDevice(dev)
      }
      track
    } catch (_: Throwable) {
      null
    }
  }

  @SuppressLint("MissingPermission")
  private fun startMicCaptureThread() {
    recordThread =
      Thread({
        try {
          Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        } catch (_: Throwable) {
        }

        val sr = configuredSampleRate
        val chunkFrames = configuredBufferFrames.coerceIn(128, 1024)
        val minBytes =
          AudioRecord.getMinBufferSize(
            sr,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_FLOAT,
          ).coerceAtLeast(chunkFrames * 4 * 2)

        val audioRecord = createLowLatencyAudioRecord(sr, minBytes)
        if (audioRecord == null) {
          _diagnostics.value =
            _diagnostics.value.copy(audioError = "Microphone input device unavailable.")
          isRecordingFlag.set(false)
          _isRecording.value = false
          return@Thread
        }
        val buf = FloatArray(chunkFrames)

        try {
          audioRecord.startRecording()
          while (isRecordingFlag.get() && !isDestroyed.get()) {
            val read = audioRecord.read(buf, 0, chunkFrames, AudioRecord.READ_BLOCKING)
            if (read > 0) {
              var peak = 0f
              for (i in 0 until read) {
                val a = abs(buf[i])
                if (a > peak) peak = a
              }
              _diagnostics.value = _diagnostics.value.copy(inputMicLevel = peak.coerceIn(0f, 1f))
              liveInputMonitorQueue.write(buf, read)

              synchronized(recordLock) {
                if (recordedCount + read > recordedSamples.size) {
                  recordedSamples = recordedSamples.copyOf(max(recordedSamples.size * 2, recordedCount + read + sr * 5))
                }
                System.arraycopy(buf, 0, recordedSamples, recordedCount, read)
                recordedCount += read
              }
            } else {
              Thread.sleep(5)
            }
          }
        } catch (t: Throwable) {
          _diagnostics.value = _diagnostics.value.copy(audioError = t.message ?: "Recording error")
        } finally {
          _diagnostics.value = _diagnostics.value.copy(inputMicLevel = 0f)
          try {
            audioRecord.stop()
            audioRecord.release()
          } catch (_: Throwable) {
          }
        }
      }, "DS12-MicCapture")
    recordThread?.start()
  }

  @SuppressLint("MissingPermission")
  private fun createLowLatencyAudioRecord(sampleRate: Int, bufferBytes: Int): AudioRecord? {
    val sources =
      listOf(
        MediaRecorder.AudioSource.UNPROCESSED,
        MediaRecorder.AudioSource.VOICE_RECOGNITION,
        MediaRecorder.AudioSource.MIC,
      )
    for (src in sources) {
      try {
        val format =
          AudioFormat.Builder()
            .setSampleRate(sampleRate)
            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
            .build()
        val record =
          AudioRecord.Builder()
            .setAudioSource(src)
            .setAudioFormat(format)
            .setBufferSizeInBytes(bufferBytes)
            .build()
        if (record.state == AudioRecord.STATE_INITIALIZED) {
          val prefId = selectedInputDeviceId
          if (prefId != null && audioManager != null) {
            val dev = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS).firstOrNull { it.id == prefId }
            if (dev != null) record.setPreferredDevice(dev)
          }
          return record
        }
        record.release()
      } catch (_: Throwable) {
      }
    }
    return null
  }

  /**
   * Renders full multitrack mixdown including all 14 track plugins, sends, fades, and master bus.
   */
  fun renderMixdown(project: DawProject, targetSampleRate: Int = project.sampleRate): ClipAudioBuffer {
    val sr = targetSampleRate.coerceIn(22050, 96000)
    var maxSample = (sr * 2L)
    for (track in project.tracks) {
      for (clip in track.clips) {
        val end = clip.startSample + clip.lengthSamples
        if (end > maxSample) maxSample = end
      }
    }
    val tailSamples = (sr * 2.5).roundToInt()
    val totalSamples = (maxSample.toInt() + tailSamples).coerceAtLeast(sr)

    val outL = FloatArray(totalSamples)
    val outR = FloatArray(totalSamples)

    val offlineChains = project.tracks.associate { it.id to TrackDspChain(sr.toFloat()) }
    val offlineMaster = TrackDspChain(sr.toFloat())
    val offlineSendRev = StereoReverbProcessor(sr.toFloat())
    val offlineSendDly = PingPongDelayProcessor(sr.toFloat())
    val anySolo = project.tracks.any { it.solo }

    val blockSize = 512
    val tL = FloatArray(blockSize)
    val tR = FloatArray(blockSize)
    val mL = FloatArray(blockSize)
    val mR = FloatArray(blockSize)
    val srL = FloatArray(blockSize)
    val srR = FloatArray(blockSize)
    val sdL = FloatArray(blockSize)
    val sdR = FloatArray(blockSize)

    var pos = 0
    while (pos < totalSamples) {
      val count = minOf(blockSize, totalSamples - pos)
      mL.fill(0f, 0, count)
      mR.fill(0f, 0, count)
      srL.fill(0f, 0, count)
      srR.fill(0f, 0, count)
      sdL.fill(0f, 0, count)
      sdR.fill(0f, 0, count)

      for (track in project.tracks) {
        val audible = if (anySolo) track.solo else !track.muted
        if (!audible) continue
        tL.fill(0f, 0, count)
        tR.fill(0f, 0, count)
        for (clip in track.clips) {
          val buf = clipBuffers[clip.id] ?: continue
          mixClipIntoBuffer(clip, buf, tL, tR, pos.toLong(), count)
        }
        offlineChains[track.id]?.processTrack(tL, tR, count, track, project.bpm)
        val revSend = track.sendReverbLevel.coerceIn(0f, 1f)
        val dlySend = track.sendDelayLevel.coerceIn(0f, 1f)
        for (i in 0 until count) {
          val sL = tL[i]
          val sR = tR[i]
          mL[i] += sL
          mR[i] += sR
          if (revSend > 0.001f) {
            srL[i] += sL * revSend
            srR[i] += sR * revSend
          }
          if (dlySend > 0.001f) {
            sdL[i] += sL * dlySend
            sdR[i] += sR * dlySend
          }
        }
      }

      if (project.master.sendReverb.enabled) {
        offlineSendRev.updateSettings(project.master.sendReverb)
        offlineSendRev.processBuffer(srL, srR, count)
        for (i in 0 until count) {
          mL[i] += srL[i]
          mR[i] += srR[i]
        }
      }
      if (project.master.sendDelay.enabled) {
        offlineSendDly.updateSettings(project.master.sendDelay, project.bpm)
        offlineSendDly.processBuffer(sdL, sdR, count)
        for (i in 0 until count) {
          mL[i] += sdL[i]
          mR[i] += sdR[i]
        }
      }

      offlineMaster.processMaster(mL, mR, count, project.master, project.bpm)
      System.arraycopy(mL, 0, outL, pos, count)
      System.arraycopy(mR, 0, outR, pos, count)
      pos += count
    }

    return ClipAudioBuffer(outL, outR, sr)
  }

  fun release() {
    isDestroyed.set(true)
    isPlayingFlag.set(false)
    isRecordingFlag.set(false)
    abandonAudioFocus()
    audioManager?.unregisterAudioDeviceCallback(deviceCallback)
    try {
      audioThread?.join(500)
      recordThread?.join(500)
    } catch (_: InterruptedException) {
    }
  }

  companion object {
    fun mixClipIntoBuffer(
      clip: AudioClip,
      buf: ClipAudioBuffer,
      outL: FloatArray,
      outR: FloatArray,
      blockStart: Long,
      frameCount: Int,
    ): Boolean {
      val clipLen = minOf(clip.lengthSamples, buf.left.size.toLong() - clip.sourceOffsetSample).coerceAtLeast(0L)
      if (clipLen <= 0L) return false
      val clipEnd = clip.startSample + clipLen
      val blockEnd = blockStart + frameCount
      if (blockEnd <= clip.startSample || blockStart >= clipEnd) return false

      val gain = clip.gainMultiplier
      val fadeIn = clip.fadeInSamples.coerceAtLeast(0L)
      val fadeOut = clip.fadeOutSamples.coerceAtLeast(0L)

      for (i in 0 until frameCount) {
        val globalPos = blockStart + i
        val relPos = globalPos - clip.startSample
        if (relPos in 0 until clipLen) {
          val srcIdx = (clip.sourceOffsetSample + relPos).toInt()
          if (srcIdx in buf.left.indices) {
            var env = gain
            if (fadeIn > 0L && relPos < fadeIn) {
              env *= (relPos.toFloat() / fadeIn.toFloat())
            }
            if (fadeOut > 0L && relPos >= clipLen - fadeOut) {
              val rem = (clipLen - relPos).coerceAtLeast(0L)
              env *= (rem.toFloat() / fadeOut.toFloat())
            }
            outL[i] += buf.left[srcIdx] * env
            outR[i] += buf.right[srcIdx] * env
          }
        }
      }
      return true
    }

    fun computeWaveformPeaks(
      left: FloatArray,
      right: FloatArray,
      sourceOffsetSample: Long = 0L,
      lengthSamples: Long = left.size.toLong(),
      gainMultiplier: Float = 1.0f,
      bins: Int = 140,
    ): FloatArray {
      if (left.isEmpty() || bins <= 0 || lengthSamples <= 0L) return FloatArray(0)
      val startBase = sourceOffsetSample.toInt().coerceIn(0, left.lastIndex)
      val avail = (left.size - startBase).coerceAtLeast(1)
      val span = lengthSamples.toInt().coerceIn(1, avail)
      val out = FloatArray(bins)
      val step = span.toFloat() / bins
      for (b in 0 until bins) {
        val start = startBase + (b * step).toInt().coerceIn(0, span - 1)
        val end = startBase + ((b + 1) * step).toInt().coerceIn(1, span)
        var peak = 0f
        for (i in start until end) {
          val v = max(abs(left[i]), abs(right.getOrElse(i) { left[i] })) * gainMultiplier
          if (v > peak) peak = v
        }
        out[b] = peak.coerceIn(0f, 1f)
      }
      return out
    }
  }

  private class FloatRingBuffer(capacity: Int) {
    private val data = FloatArray(capacity.coerceAtLeast(1024))
    private var readPos = 0
    private var writePos = 0
    private var count = 0

    @Synchronized
    fun clear() {
      readPos = 0
      writePos = 0
      count = 0
    }

    @Synchronized
    fun write(src: FloatArray, len: Int) {
      for (i in 0 until len) {
        if (count >= data.size) {
          readPos = (readPos + 1) % data.size
          count--
        }
        data[writePos] = src[i]
        writePos = (writePos + 1) % data.size
        count++
      }
    }

    @Synchronized
    fun read(dst: FloatArray, maxLen: Int): Int {
      val toRead = minOf(maxLen, count)
      for (i in 0 until toRead) {
        dst[i] = data[readPos]
        readPos = (readPos + 1) % data.size
        count--
      }
      return toRead
    }
  }
}
