package com.example.domain

import android.Manifest
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.data.model.EmergencyContacts
import com.example.receiver.EmergencyActionReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

enum class EmergencyStage {
    IDLE,
    PRE_CALL_ALERT,    // Intense vibration + sound alarm + bottom popup
    DIALING,           // Autocall connecting/ringing
    CALL_CONNECTED,    // Call answered, broadcasting pre-recorded emergency audio
    CALL_UNANSWERED    // Loop to next contact in priority chain
}

enum class CallTarget(val label: String) {
    AMBULANCE("Ambulance"),
    RELATIVE("Relative"),
    EMERGENCY_NUMBER("Emergency Number")
}

data class EmergencyState(
    val stage: EmergencyStage = EmergencyStage.IDLE,
    val triggerReason: String = "",
    val countdownRemainingSec: Int = 10,
    val currentTarget: CallTarget = CallTarget.AMBULANCE,
    val currentTargetNumber: String = "",
    val callDurationSec: Int = 0,
    val loopCount: Int = 1,
    val isDemoMode: Boolean = false,
    val isBroadcastingAudio: Boolean = false
)

class EmergencyManager(
    private val context: Context,
    private val scope: CoroutineScope
) : TextToSpeech.OnInitListener {

    companion object {
        private const val TAG = "EmergencyManager"
        const val LOCKSCREEN_CHANNEL_ID = "diacpatch_lockscreen_emergency"
        const val LOCKSCREEN_NOTIFICATION_ID = 9911
        const val PRE_CALL_TIMEOUT_SEC = 10
        const val CALL_SIM_RING_SEC = 5
        const val CALL_SIM_CONNECTED_SEC = 8
    }

    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val keyguardManager =
        context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager

    private var vibrator: Vibrator? = null
    private var alarmRingtone: Ringtone? = null
    private var toneGenerator: ToneGenerator? = null
    private var alarmToneJob: Job? = null

    private var textToSpeech: TextToSpeech? = null
    private var isTtsReady = false

    private val _emergencyState = MutableStateFlow(EmergencyState())
    val emergencyState: StateFlow<EmergencyState> = _emergencyState.asStateFlow()

    private var emergencyJob: Job? = null
    var contacts: EmergencyContacts = EmergencyContacts()

    init {
        createNotificationChannel()
        initVibrator()
        initAlarmSound()
        textToSpeech = TextToSpeech(context, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            textToSpeech?.language = Locale.US
            isTtsReady = true
        }
    }

    private fun initVibrator() {
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vibratorManager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private fun initAlarmSound() {
        try {
            val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            alarmRingtone = RingtoneManager.getRingtone(context, alarmUri)?.apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                }
            }
            toneGenerator = ToneGenerator(AudioManager.STREAM_ALARM, 100)
        } catch (e: Exception) {
            Log.w(TAG, "Alarm sound init failed: ${e.message}")
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                LOCKSCREEN_CHANNEL_ID,
                "DiacPatch Lock Screen Emergency Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Critical alerts displayed on the lockscreen with instant Call and Cancel actions"
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 200, 500, 200, 500)
                setBypassDnd(true)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    /**
     * Trigger the full emergency pipeline.
     */
    fun triggerEmergency(reason: String, isDemo: Boolean = false) {
        if (_emergencyState.value.stage != EmergencyStage.IDLE) {
            return // Already active
        }

        // Start ringing emergency alarm sound and intense vibration
        startAlarmSoundAndVibration()

        // Check if phone is in lock screen:
        // Only show notification if phone is locked, with instant call/not call buttons!
        if (keyguardManager.isKeyguardLocked) {
            showLockscreenNotification(reason)
        } else {
            // Unlocked: In-app bottom popup displays instead, regular notification is omitted
            notificationManager.cancel(LOCKSCREEN_NOTIFICATION_ID)
        }

        _emergencyState.value = EmergencyState(
            stage = EmergencyStage.PRE_CALL_ALERT,
            triggerReason = reason,
            countdownRemainingSec = PRE_CALL_TIMEOUT_SEC,
            currentTarget = CallTarget.AMBULANCE,
            currentTargetNumber = contacts.ambulanceNumber,
            isDemoMode = isDemo
        )

        emergencyJob?.cancel()
        emergencyJob = scope.launch(Dispatchers.Main) {
            runPreCallCountdown()
        }
    }

    private suspend fun runPreCallCountdown() {
        var remaining = PRE_CALL_TIMEOUT_SEC
        while (remaining > 0 && _emergencyState.value.stage == EmergencyStage.PRE_CALL_ALERT) {
            _emergencyState.value = _emergencyState.value.copy(countdownRemainingSec = remaining)
            delay(1000L)
            remaining--
        }

        if (_emergencyState.value.stage == EmergencyStage.PRE_CALL_ALERT) {
            // Timeout expired without user cancel -> Autocall sequence begins
            executePriorityCallSequence()
        }
    }

    /**
     * Executes Priority Calling Chain:
     * Ambulance Autocall ➔ Relative Autocall ➔ Emergency Number Autocall (Looping)
     */
    private suspend fun executePriorityCallSequence() {
        stopAlarmSoundAndVibration()
        notificationManager.cancel(LOCKSCREEN_NOTIFICATION_ID)

        val chain = listOf(
            Pair(CallTarget.AMBULANCE, contacts.ambulanceNumber),
            Pair(CallTarget.RELATIVE, contacts.relativeNumber),
            Pair(CallTarget.EMERGENCY_NUMBER, contacts.emergencyNumber)
        )

        var loop = 1
        while (scope.isActive && _emergencyState.value.stage != EmergencyStage.IDLE) {
            for ((target, number) in chain) {
                if (_emergencyState.value.stage == EmergencyStage.IDLE) return

                // 1. Dialing Stage
                _emergencyState.value = _emergencyState.value.copy(
                    stage = EmergencyStage.DIALING,
                    currentTarget = target,
                    currentTargetNumber = number,
                    callDurationSec = 0,
                    loopCount = loop,
                    isBroadcastingAudio = false
                )

                // Always trigger real phone calling during both live monitoring and demo mode!
                launchSystemDialerIntent(number)

                delay(CALL_SIM_RING_SEC * 1000L)
                if (_emergencyState.value.stage == EmergencyStage.IDLE) return

                // 2. Connected Stage & Audio Broadcast
                _emergencyState.value = _emergencyState.value.copy(
                    stage = EmergencyStage.CALL_CONNECTED,
                    isBroadcastingAudio = true
                )

                playPatientEmergencyMessage()

                for (sec in 1..CALL_SIM_CONNECTED_SEC) {
                    delay(1000L)
                    if (_emergencyState.value.stage != EmergencyStage.CALL_CONNECTED) break
                    _emergencyState.value = _emergencyState.value.copy(callDurationSec = sec)
                }

                if (_emergencyState.value.stage == EmergencyStage.IDLE) return

                // 3. Unanswered / Cycle fallback to next in chain
                _emergencyState.value = _emergencyState.value.copy(
                    stage = EmergencyStage.CALL_UNANSWERED,
                    isBroadcastingAudio = false
                )
                stopVoiceBroadcast()
                delay(2000L)
            }
            loop++
        }
    }

    private fun playPatientEmergencyMessage() {
        val message = contacts.preRecordedVoiceMessage
        if (isTtsReady) {
            textToSpeech?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "EMERGENCY_BROADCAST")
        }
    }

    private fun stopVoiceBroadcast() {
        try {
            textToSpeech?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping TTS: ${e.message}")
        }
    }

    /**
     * Executes a real phone call:
     * 1. Attempts direct automated call via ACTION_CALL if CALL_PHONE permission is granted.
     * 2. Falls back to ACTION_DIAL opening the system dialer pre-loaded with the contact number.
     */
    private fun launchSystemDialerIntent(phoneNumber: String) {
        val cleanNumber = phoneNumber.trim().ifEmpty { contacts.ambulanceNumber.trim().ifEmpty { "911" } }
        Log.d(TAG, "Initiating real emergency phone call to: $cleanNumber")

        // 1. Direct call if CALL_PHONE permission is granted
        try {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
                val callIntent = Intent(Intent.ACTION_CALL).apply {
                    data = Uri.parse("tel:$cleanNumber")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(callIntent)
                Log.d(TAG, "Direct ACTION_CALL initiated for $cleanNumber")
                return
            }
        } catch (e: Exception) {
            Log.w(TAG, "Direct ACTION_CALL failed, falling back to ACTION_DIAL: ${e.message}")
        }

        // 2. Fallback: Open system dialer pre-filled with the number ready to place call
        try {
            val dialIntent = Intent(Intent.ACTION_DIAL).apply {
                data = Uri.parse("tel:$cleanNumber")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(dialIntent)
            Log.d(TAG, "System ACTION_DIAL opened for $cleanNumber")
        } catch (e: Exception) {
            Log.e(TAG, "Could not launch dialer: ${e.message}")
        }
    }

    fun userConfirmCallNow() {
        if (_emergencyState.value.stage == EmergencyStage.PRE_CALL_ALERT) {
            emergencyJob?.cancel()
            emergencyJob = scope.launch(Dispatchers.Main) {
                executePriorityCallSequence()
            }
        }
    }

    fun cancelEmergency() {
        emergencyJob?.cancel()
        stopAlarmSoundAndVibration()
        stopVoiceBroadcast()
        _emergencyState.value = EmergencyState(stage = EmergencyStage.IDLE)
        notificationManager.cancel(LOCKSCREEN_NOTIFICATION_ID)
    }

    /**
     * Rings loud emergency alarm and intense vibration whether locked or not.
     */
    private fun startAlarmSoundAndVibration() {
        startIntenseVibration()

        // Ring audible alarm tone
        try {
            if (alarmRingtone?.isPlaying == false) {
                alarmRingtone?.play()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Ringtone play failed: ${e.message}")
        }

        // Auxiliary continuous beeping tone loop for guaranteed audible alarm
        alarmToneJob?.cancel()
        alarmToneJob = scope.launch(Dispatchers.Default) {
            while (isActive && _emergencyState.value.stage == EmergencyStage.PRE_CALL_ALERT) {
                try {
                    toneGenerator?.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, 450)
                } catch (e: Exception) {
                    // ignore
                }
                delay(600L)
            }
        }
    }

    private fun stopAlarmSoundAndVibration() {
        stopVibration()
        alarmToneJob?.cancel()
        try {
            if (alarmRingtone?.isPlaying == true) {
                alarmRingtone?.stop()
            }
        } catch (e: Exception) {
            // ignore
        }
        try {
            toneGenerator?.stopTone()
        } catch (e: Exception) {
            // ignore
        }
    }

    private fun startIntenseVibration() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val timings = longArrayOf(0, 600, 150, 600, 150, 600)
                val amplitudes = intArrayOf(0, 255, 0, 255, 0, 255)
                vibrator?.vibrate(VibrationEffect.createWaveform(timings, amplitudes, 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(longArrayOf(0, 600, 150, 600), 0)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Vibration failed: ${e.message}")
        }
    }

    private fun stopVibration() {
        try {
            vibrator?.cancel()
        } catch (e: Exception) {
            Log.w(TAG, "Vibration cancel failed: ${e.message}")
        }
    }

    /**
     * Posts interactive Lockscreen Notification with CALL NOW and CANCEL actions
     * visible directly on lock screen without unlocking phone.
     */
    private fun showLockscreenNotification(reason: String) {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)

        // Intent to call now
        val callNowIntent = Intent(context, EmergencyActionReceiver::class.java).apply {
            action = EmergencyActionReceiver.ACTION_CALL_NOW
        }
        val callNowPendingIntent = PendingIntent.getBroadcast(context, 101, callNowIntent, flags)

        // Intent to cancel
        val cancelIntent = Intent(context, EmergencyActionReceiver::class.java).apply {
            action = EmergencyActionReceiver.ACTION_CANCEL
        }
        val cancelPendingIntent = PendingIntent.getBroadcast(context, 102, cancelIntent, flags)

        // Full-screen open app intent
        val openIntent = Intent(context, MainActivity::class.java).apply {
            this.flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(context, 100, openIntent, flags)

        val notification = NotificationCompat.Builder(context, LOCKSCREEN_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("CRITICAL HEALTH ALERT • DiacPatch")
            .setContentText(reason)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$reason\n\nAutocall to Ambulance (${contacts.ambulanceNumber}) in 10s. Choose action without unlocking:"))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(openPendingIntent, true)
            .addAction(android.R.drawable.ic_menu_call, "CALL NOW", callNowPendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "CANCEL (I'M OK)", cancelPendingIntent)
            .setOngoing(true)
            .setAutoCancel(false)
            .build()

        notificationManager.notify(LOCKSCREEN_NOTIFICATION_ID, notification)
    }

    fun destroy() {
        cancelEmergency()
        try {
            toneGenerator?.release()
        } catch (e: Exception) {
            // ignore
        }
        try {
            textToSpeech?.shutdown()
        } catch (e: Exception) {
            // ignore
        }
    }
}
