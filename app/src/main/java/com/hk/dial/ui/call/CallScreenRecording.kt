package com.hk.dial.ui.call

import android.Manifest
import android.content.Context
import android.media.MediaRecorder
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.hk.dial.data.recordings.CallRecordingStore

/** Recording state and side effects for the active in-call screen. */
internal class CallRecordingState(
    private val context: Context,
    private val number: String,
) {
    var recording by mutableStateOf(false)
        private set

    internal var recorder: MediaRecorder? = null
    internal var recordingFd: ParcelFileDescriptor? = null
    internal var recordingUri: Uri? = null
    internal var recordingStart: Long = 0L
    internal var autoRecordAttempted: Boolean = false
    internal lateinit var requestPermissions: (Array<String>) -> Unit

    fun stop() {
        val activeRecorder = recorder ?: return
        runCatching { activeRecorder.stop() }
        runCatching { activeRecorder.release() }
        runCatching { recordingFd?.close() }
        val duration = (SystemClock.elapsedRealtime() - recordingStart).coerceAtLeast(0)
        recorder = null
        recordingFd = null
        recording = false
        recordingStart = 0L
        recordingUri?.let { CallRecordingStore.finalize(context, it, duration) }
        recordingUri = null
        Toast.makeText(context, "Recording saved to Recordings", Toast.LENGTH_SHORT).show()
    }

    fun start() {
        val uri = CallRecordingStore.createPending(context, number)
        if (uri == null) {
            Toast.makeText(context, "Could not start recording", Toast.LENGTH_SHORT).show()
            return
        }
        val descriptor = CallRecordingStore.openForWrite(context, uri)
        if (descriptor == null) {
            CallRecordingStore.discard(context, uri)
            Toast.makeText(context, "Could not start recording", Toast.LENGTH_SHORT).show()
            return
        }
        recordingFd = descriptor
        fun tryStart(source: Int, fd: ParcelFileDescriptor): MediaRecorder {
            return MediaRecorder(context).apply {
                setAudioSource(source)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setOutputFile(fd.fileDescriptor)
                prepare()
                start()
            }
        }

        val started = runCatching { tryStart(MediaRecorder.AudioSource.VOICE_RECOGNITION, descriptor) }
            .recoverCatching {
                runCatching { descriptor.close() }
                val fd2 = CallRecordingStore.openForWrite(context, uri)
                    ?: throw IllegalStateException("Could not reopen recording file")
                recordingFd = fd2
                tryStart(MediaRecorder.AudioSource.MIC, fd2)
            }
        if (started.isSuccess) {
            recorder = started.getOrNull()
            recordingUri = uri
            recordingStart = SystemClock.elapsedRealtime()
            recording = true
            Toast.makeText(context, "Recording started", Toast.LENGTH_SHORT).show()
        } else {
            runCatching { recordingFd?.close() }
            CallRecordingStore.discard(context, uri)
            recordingUri = null
            recordingFd = null
            Toast.makeText(context, "Could not start recording", Toast.LENGTH_SHORT).show()
        }
    }

    fun toggle() {
        if (recording) {
            stop()
            return
        }
        when {
            !CallRecordingStore.hasMicrophonePermission(context) -> {
                Toast.makeText(context, "Microphone permission is needed to record", Toast.LENGTH_SHORT).show()
                requestPermissions(
                    arrayOf(Manifest.permission.RECORD_AUDIO, *CallRecordingStore.storagePermissions())
                )
            }
            !CallRecordingStore.hasStoragePermission(context) -> {
                Toast.makeText(context, "Storage permission is needed to save recordings", Toast.LENGTH_SHORT).show()
                requestPermissions(CallRecordingStore.storagePermissions())
            }
            else -> start()
        }
    }

    fun onPermissionResult(result: Map<String, Boolean>) {
        when {
            result[Manifest.permission.RECORD_AUDIO] != true ->
                Toast.makeText(context, "Microphone permission is needed to record", Toast.LENGTH_SHORT).show()
            CallRecordingStore.storagePermissions().any { result[it] != true } ->
                Toast.makeText(context, "Storage permission is needed to save recordings", Toast.LENGTH_SHORT).show()
            else -> start()
        }
    }

    fun autoStartIfNeeded(active: Boolean, enabled: Boolean) {
        if (active && enabled && !recording && !autoRecordAttempted) {
            autoRecordAttempted = true
            if (CallRecordingStore.hasMicrophonePermission(context) && CallRecordingStore.hasStoragePermission(context)) {
                start()
            }
        }
    }

    fun dispose() {
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        runCatching { recordingFd?.close() }
        CallRecordingStore.discard(context, recordingUri)
    }
}

@Composable
internal fun rememberCallRecording(context: Context, number: String, active: Boolean): CallRecordingState {
    val state = remember(context, number) { CallRecordingState(context, number) }
    val recordPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        state.onPermissionResult(result)
    }
    state.requestPermissions = recordPermissions::launch
    val autoRecordEnabled = remember {
        context.getSharedPreferences("dial_settings", Context.MODE_PRIVATE).getBoolean("auto_record_calls", false)
    }
    LaunchedEffect(active, autoRecordEnabled) {
        state.autoStartIfNeeded(active, autoRecordEnabled)
    }
    DisposableEffect(state) {
        onDispose { state.dispose() }
    }
    return state
}
