package com.example.healthagent.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.healthagent.MainActivity
import com.example.healthagent.data.local.AppDatabase
import com.example.healthagent.data.model.Message
import com.example.healthagent.data.model.MessageRole
import com.example.healthagent.data.model.UserProfile
import com.example.healthagent.data.remote.ChatRequest
import com.example.healthagent.data.remote.ChatResponse
import com.example.healthagent.data.remote.RetrofitInstance
import com.example.healthagent.data.remote.TtsRequest
import com.example.healthagent.data.repository.UserRepository
import com.example.healthagent.util.LocationHelper
import com.example.healthagent.util.SmsHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sqrt

class GyroscopeService : Service(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private var gyroscope: Sensor? = null

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(serviceJob + Dispatchers.IO)
    private var lastOccurrenceTime = 0L
    private var mediaPlayer: MediaPlayer? = null

    companion object {
        private const val CHANNEL_ID = "health_monitor_channel"
        private const val ALERT_CHANNEL_ID = "health_alert_channel"
        private const val MEDICAL_ID_CHANNEL_ID = "medical_id_channel"
        private const val NOTIFICATION_ID = 2001
        private const val ALERT_NOTIFICATION_ID = 2002
        private const val MEDICAL_ID_NOTIFICATION_ID = 2003
        private const val OCCURRENCE_COOLDOWN_MS = 30_000L

        /** Combined gyroscope magnitude threshold in rad/s to classify an abnormal event. */
        private const val GYRO_THRESHOLD = 1.0f

        const val EXTRA_EMERGENCY = "emergency_mode"

        fun start(context: Context) {
            val intent = Intent(context, GyroscopeService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent)
            else context.startService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, GyroscopeService::class.java))
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, buildMonitorNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(NOTIFICATION_ID, buildMonitorNotification())
        }

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        gyroscope = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        gyroscope?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    override fun onDestroy() {
        sensorManager.unregisterListener(this)
        stopAudio()
        serviceJob.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_GYROSCOPE) return
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val magnitude = sqrt(x * x + y * y + z * z)

        val now = System.currentTimeMillis()
        if (magnitude > GYRO_THRESHOLD && now - lastOccurrenceTime > OCCURRENCE_COOLDOWN_MS) {
            lastOccurrenceTime = now
            handleOccurrence(now)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    // ─── Emergency Flow ─────────────────────────────────────────────────

    private fun handleOccurrence(occurrenceTime: Long) {
        serviceScope.launch {
            val userRepo = UserRepository(applicationContext)
            val messageDao = AppDatabase.getInstance(applicationContext).messageDao()
            val api = RetrofitInstance.api

            val locationHelper = LocationHelper(applicationContext)
            val hasLocation = checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
            val location = if (hasLocation) locationHelper.getLastLocation() else null
            val locationStr = locationHelper.formatLocation(location)
            val timeStr = SimpleDateFormat("HH:mm, MMM dd yyyy", Locale.getDefault()).format(Date(occurrenceTime))

            val name = userRepo.getUserName()
            val profile = userRepo.getUserProfileOnce()
            val contacts = userRepo.getEmergencyContactsOnce()

            // 1. Send occurrence prompt to LLM, capture response, save to DB
            val occurrencePrompt = buildOccurrencePrompt(locationStr, timeStr)
            var llmResponse: ChatResponse? = null
            try {
                val resp = api.sendText(ChatRequest(message = occurrencePrompt))
                if (resp.isSuccessful) {
                    llmResponse = resp.body()
                    if (llmResponse != null && llmResponse.reply.isNotBlank()) {
                        messageDao.insert(
                            Message(
                                content = llmResponse.reply,
                                role = MessageRole.AGENT,
                                emotion = llmResponse.emotion ?: ""
                            )
                        )
                    }
                }
            } catch (_: Exception) { }

            // 2. Play LLM response as audio via /api/tts
            if (llmResponse != null && llmResponse.reply.isNotBlank()) {
                speakViaTts(llmResponse)
            }

            // 3. Send enhanced SMS to all emergency contacts
            val emergencyContactTime = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            if (contacts.isNotEmpty()) {
                val smsHelper = SmsHelper(applicationContext)
                val smsText = buildSmsAlert(name, profile, locationStr, timeStr, emergencyContactTime)
                contacts.forEach { contact -> smsHelper.sendSms(contact.phone, smsText) }
            }

            // 4. Send incident report via email
            val emailAddr = profile?.emergencyEmail?.trim()
            if (!emailAddr.isNullOrBlank()) {
                val subject = "HEALTH ALERT – Possible fall detected for ${
                    profile.preferredName.ifBlank { profile.name.ifBlank { name.ifBlank { "Patient" } } }
                }"
                val body = buildIncidentReportEmail(name, profile, locationStr, timeStr, emergencyContactTime, llmResponse)
                sendEmailSilently(emailAddr, subject, body)
            }

            // 5. Post a high-priority alert notification
            sendAlertNotification()

            // 6. Post persistent medical ID lock-screen notification
            sendMedicalIdNotification(name, profile, locationStr, timeStr)

            // 7. Launch MainActivity over lock screen in emergency mode
            launchEmergencyActivity()
        }
    }

    // ─── LLM Prompt ─────────────────────────────────────────────────────

    private fun buildOccurrencePrompt(location: String, time: String): String =
        "FALL_DETECTION_ALERT: The user may have fallen or received an unexpected impact. " +
        "Detected at: $time. Location: $location. " +
        "Please communicate to the user both in written and through audio, maintaining a " +
        "communication thread: give her support, ask if she needs assistance, and suggest useful " +
        "directions. Balance the assumed physical needs with the emotional needs of such a moment. " +
        "If the user contacts Emergency Services, prepare a concise summary of the user's medical " +
        "information relevant to the nature of this occurrence and send it to the user."

    // ─── TTS playback ───────────────────────────────────────────────────

    private suspend fun speakViaTts(response: ChatResponse) {
        try {
            val api = RetrofitInstance.api
            val ttsReq = TtsRequest(
                text = response.reply,
                speed = response.tts_speed ?: 0f,
                temp = response.tts_temp ?: 0.65f
            )
            val ttsResp = api.textToSpeech(ttsReq)
            if (ttsResp.isSuccessful) {
                val audioBytes = ttsResp.body()?.bytes()
                if (audioBytes != null && audioBytes.size > 200) {
                    playAudioBytes(audioBytes)
                }
            }
        } catch (_: Exception) { }
    }

    private suspend fun playAudioBytes(bytes: ByteArray) {
        val tmpFile = File.createTempFile("tts_emergency_", ".audio", cacheDir)
        FileOutputStream(tmpFile).use { it.write(bytes) }

        withContext(Dispatchers.Main) {
            stopAudio()
            mediaPlayer = MediaPlayer().apply {
                setDataSource(tmpFile.absolutePath)
                setOnCompletionListener { mp ->
                    mp.release()
                    mediaPlayer = null
                    tmpFile.delete()
                }
                setOnErrorListener { mp, _, _ ->
                    mp.release()
                    mediaPlayer = null
                    tmpFile.delete()
                    true
                }
                prepare()
                start()
            }
        }
    }

    private fun stopAudio() {
        mediaPlayer?.apply { if (isPlaying) stop(); release() }
        mediaPlayer = null
    }

    // ─── SMS ────────────────────────────────────────────────────────────

    private fun buildSmsAlert(
        userName: String,
        profile: UserProfile?,
        location: String,
        incidentTime: String,
        contactTime: String
    ): String {
        val displayName = profile?.preferredName?.ifBlank { null }
            ?: profile?.name?.ifBlank { null }
            ?: userName.ifBlank { "Your contact" }
        return "HEALTH ALERT from HealthAgent\n" +
            "Incident: Possible fall or unexpected impact\n" +
            "Patient: $displayName\n" +
            "Time of incident: $incidentTime\n" +
            "Location: $location\n" +
            "Emergency services contacted at: $contactTime\n" +
            "Please check on them immediately."
    }

    // ─── Email ──────────────────────────────────────────────────────────

    private fun buildIncidentReportEmail(
        userName: String,
        profile: UserProfile?,
        location: String,
        incidentTime: String,
        contactTime: String,
        llmResponse: ChatResponse?
    ): String {
        val displayName = profile?.preferredName?.ifBlank { null }
            ?: profile?.name?.ifBlank { null }
            ?: userName.ifBlank { "Unknown" }

        return buildString {
            appendLine("INCIDENT REPORT — HealthAgent")
            appendLine("========================================")
            appendLine()
            appendLine("Incident type: Possible fall / unexpected impact")
            appendLine("Time of incident: $incidentTime")
            appendLine("Location: $location")
            appendLine("Emergency services contacted at: $contactTime")
            appendLine()
            appendLine("PATIENT INFORMATION")
            appendLine("----------------------------------------")
            appendLine("Name: $displayName")
            if (!profile?.age.isNullOrBlank()) appendLine("Age: ${profile!!.age}")
            if (!profile?.sex.isNullOrBlank()) appendLine("Sex: ${profile!!.sex}")
            if (!profile?.bloodType.isNullOrBlank()) appendLine("Blood type: ${profile!!.bloodType}")
            if (!profile?.weight.isNullOrBlank()) appendLine("Weight: ${profile!!.weight}")
            if (!profile?.height.isNullOrBlank()) appendLine("Height: ${profile!!.height}")
            if (!profile?.conditions.isNullOrBlank()) appendLine("Conditions: ${profile!!.conditions}")
            if (!profile?.medications.isNullOrBlank()) appendLine("Medications: ${profile!!.medications}")
            if (!profile?.allergies.isNullOrBlank()) appendLine("ALLERGIES: ${profile!!.allergies}")
            if (!profile?.primaryPhysician.isNullOrBlank()) appendLine("Primary physician: ${profile!!.primaryPhysician}")
            if (!profile?.insuranceInfo.isNullOrBlank()) appendLine("Insurance: ${profile!!.insuranceInfo}")
            if (llmResponse != null && llmResponse.reply.isNotBlank()) {
                appendLine()
                appendLine("AI ASSESSMENT")
                appendLine("----------------------------------------")
                appendLine(llmResponse.reply)
            }
            appendLine()
            appendLine("This report was auto-generated by HealthAgent.")
        }
    }

    /**
     * Sends an email using ACTION_SENDTO. On devices with a configured default
     * mail app this will launch silently in the background or show a brief toast.
     */
    private fun sendEmailSilently(recipient: String, subject: String, body: String) {
        try {
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:")
                putExtra(Intent.EXTRA_EMAIL, arrayOf(recipient))
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, body)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(packageManager) != null) {
                startActivity(intent)
            }
        } catch (_: Exception) { }
    }

    // ─── Launch Activity over lock screen ───────────────────────────────

    private fun launchEmergencyActivity() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_EMERGENCY, true)
        }
        startActivity(intent)
    }

    // ─── Notifications ──────────────────────────────────────────────────

    private fun sendAlertNotification() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra(EXTRA_EMERGENCY, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 1, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setContentTitle("Health Alert – Are you okay?")
            .setContentText("An unusual movement was detected. Tap to open your health assistant.")
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentIntent(pendingIntent)
            .setFullScreenIntent(pendingIntent, true)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            .setVibrate(longArrayOf(0, 500, 200, 500, 200, 500))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(ALERT_NOTIFICATION_ID, notification)
    }

    private fun sendMedicalIdNotification(
        userName: String,
        profile: UserProfile?,
        location: String,
        time: String
    ) {
        val displayName = profile?.preferredName?.ifBlank { null }
            ?: profile?.name?.ifBlank { null }
            ?: userName.ifBlank { "Unknown" }

        val title = "MEDICAL ID — $displayName"

        val lines = buildList {
            if (!profile?.age.isNullOrBlank()) add("Age: ${profile!!.age}")
            if (!profile?.sex.isNullOrBlank()) add("Sex: ${profile!!.sex}")
            if (!profile?.bloodType.isNullOrBlank()) add("Blood type: ${profile!!.bloodType}")
            if (!profile?.weight.isNullOrBlank()) add("Weight: ${profile!!.weight}")
            if (!profile?.height.isNullOrBlank()) add("Height: ${profile!!.height}")
            if (!profile?.conditions.isNullOrBlank()) add("Conditions: ${profile!!.conditions}")
            if (!profile?.medications.isNullOrBlank()) add("Medications: ${profile!!.medications}")
            if (!profile?.allergies.isNullOrBlank()) add("ALLERGIES: ${profile!!.allergies}")
            if (!profile?.primaryPhysician.isNullOrBlank()) add("Physician: ${profile!!.primaryPhysician}")
            if (!profile?.insuranceInfo.isNullOrBlank()) add("Insurance: ${profile!!.insuranceInfo}")
            add("")
            add("EVENT: Possible fall at $time")
            add("Location: $location")
        }

        val bigText = lines.joinToString("\n")
        val summaryLine = "Medical info for first responders"

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra(EXTRA_EMERGENCY, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 2, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, MEDICAL_ID_CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(summaryLine)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setSmallIcon(android.R.drawable.ic_menu_my_calendar)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .build()

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(MEDICAL_ID_NOTIFICATION_ID, notification)
    }

    private fun buildMonitorNotification(): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Health Monitor Active")
            .setContentText("Monitoring for unusual activity")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val monitorChannel = NotificationChannel(
                CHANNEL_ID, "Health Monitor", NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Background gyroscope monitoring" }
            nm.createNotificationChannel(monitorChannel)

            val alertChannel = NotificationChannel(
                ALERT_CHANNEL_ID, "Fall Alerts", NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Urgent alerts when a fall or impact is detected"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 200, 500, 200, 500)
                setSound(
                    findRingtoneByName("Atomic"),
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
            }
            nm.createNotificationChannel(alertChannel)

            val medicalIdChannel = NotificationChannel(
                MEDICAL_ID_CHANNEL_ID, "Medical ID (Lock Screen)", NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Shows patient medical info on the lock screen during emergencies"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setShowBadge(true)
            }
            nm.createNotificationChannel(medicalIdChannel)
        }
    }

    /** Looks up a system ringtone/alarm/notification by display name. Falls back to default alarm. */
    private fun findRingtoneByName(name: String): android.net.Uri {
        val types = intArrayOf(
            android.media.RingtoneManager.TYPE_ALARM,
            android.media.RingtoneManager.TYPE_RINGTONE,
            android.media.RingtoneManager.TYPE_NOTIFICATION
        )
        for (type in types) {
            val mgr = android.media.RingtoneManager(this)
            mgr.setType(type)
            val cursor = mgr.cursor
            while (cursor.moveToNext()) {
                val title = cursor.getString(android.media.RingtoneManager.TITLE_COLUMN_INDEX)
                if (title.equals(name, ignoreCase = true)) {
                    return mgr.getRingtoneUri(cursor.position)
                }
            }
        }
        return android.provider.Settings.System.DEFAULT_ALARM_ALERT_URI
    }
}
