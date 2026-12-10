package com.mochi.companion

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.service.notification.NotificationListenerService
import java.nio.charset.StandardCharsets
import java.util.UUID

class MochiListener : NotificationListenerService() {

    companion object {
        var instance: MochiListener? = null

        @Volatile var status: String = "Starting…"
        @Volatile var petSpecies: Int = 0
        @Volatile var currentMood: String = "IDLE"
        @Volatile var hungerPct: Int = 100
        @Volatile var playPct: Int = 40
        @Volatile var lovePct: Int = 30
        @Volatile var angerPct: Int = 5
        @Volatile var fedCount: Int = 0
        @Volatile var smileCount: Int = 0

        val MOCHI_SVC: UUID = UUID.fromString("4d6f6368-6900-4f4b-8000-000000000001")
        val MOCHI_CH: UUID = UUID.fromString("4d6f6368-6900-4f4b-8000-000000000002")
        val MOCHI_STAT_CH: UUID = UUID.fromString("4d6f6368-6900-4f4b-8000-000000000003")
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        const val REMINDER_CHANNEL_ID = "mochi_tamagotchi_alerts"
    }

    private val handler = Handler(Looper.getMainLooper())
    private var btAdapter: BluetoothAdapter? = null
    private var gatt: BluetoothGatt? = null
    private var mediaChar: BluetoothGattCharacteristic? = null
    private var scanning = false
    private var connected = false

    private var sessionMgr: MediaSessionManager? = null
    private var activeController: MediaController? = null

    private var lastAlertMood = ""
    private var lastAlertTimeMs = 0L

    private fun hasBtPerms(): Boolean {
        return if (Build.VERSION.SDK_INT >= 31) {
            checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        createReminderChannel()
        val bm = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        btAdapter = bm?.adapter
        setupMediaSessions()
        startScan()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        setupMediaSessions()
        if (!connected) startScan()
    }

    override fun onDestroy() {
        stopScan()
        closeGatt()
        activeController?.unregisterCallback(mediaCb)
        instance = null
        super.onDestroy()
    }

    fun reconnect() {
        handler.post {
            stopScan()
            closeGatt()
            startScan()
        }
    }

    fun sendCommand(cmd: String) {
        handler.post {
            writePayload(cmd)
        }
    }

    @SuppressLint("MissingPermission")
    private fun writePayload(payload: String) {
        val g = gatt ?: return
        val ch = mediaChar ?: return
        if (!connected || !hasBtPerms()) return
        val data = payload.toByteArray(StandardCharsets.UTF_8)
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                g.writeCharacteristic(ch, data, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE)
            } else {
                @Suppress("DEPRECATION")
                ch.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                @Suppress("DEPRECATION")
                ch.value = data
                @Suppress("DEPRECATION")
                g.writeCharacteristic(ch)
            }
        } catch (_: Exception) {
        }
    }

    @SuppressLint("MissingPermission")
    private fun closeGatt() {
        connected = false
        mediaChar = null
        try {
            gatt?.disconnect()
            gatt?.close()
        } catch (_: Exception) {
        }
        gatt = null
    }

    @SuppressLint("MissingPermission")
    private fun startScan() {
        val adapter = btAdapter
        if (adapter == null || !adapter.isEnabled) {
            status = "Bluetooth is turned off"
            return
        }
        if (!hasBtPerms()) {
            status = "Waiting for Bluetooth permission"
            return
        }
        if (scanning || connected) return

        val scanner = adapter.bluetoothLeScanner ?: run {
            status = "BLE scanner unavailable"
            return
        }

        status = "Looking for Mochi…"
        scanning = true
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        try {
            scanner.startScan(null, settings, scanCb)
        } catch (e: Exception) {
            scanning = false
            status = "Scan error: ${e.message}"
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopScan() {
        if (!scanning) return
        scanning = false
        try {
            if (hasBtPerms()) {
                btAdapter?.bluetoothLeScanner?.stopScan(scanCb)
            }
        } catch (_: Exception) {
        }
    }

    private val scanCb = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            if (!hasBtPerms() || connected) return
            val device = result.device ?: return
            val record = result.scanRecord
            val name = record?.deviceName ?: device.name ?: ""
            val hasUuid = record?.serviceUuids?.contains(ParcelUuid(MOCHI_SVC)) == true

            if (hasUuid || name.equals("Mochi", ignoreCase = true) || name.equals("Mochi2", ignoreCase = true)) {
                stopScan()
                status = "Found Mochi, setting up…"
                gatt = device.connectGatt(this@MochiListener, false, gattCb, BluetoothDevice.TRANSPORT_LE)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            scanning = false
            status = "Scan failed ($errorCode)"
        }
    }

    private val gattCb = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(g: BluetoothGatt, st: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                status = "Found Mochi, setting up…"
                g.requestMtu(185)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                connected = false
                mediaChar = null
                g.close()
                if (gatt == g) gatt = null
                status = "Disconnected — retrying…"
                handler.postDelayed({ startScan() }, 2000)
            }
        }

        @SuppressLint("MissingPermission")
        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, st: Int) {
            g.discoverServices()
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(g: BluetoothGatt, st: Int) {
            val svc = g.getService(MOCHI_SVC)
            val ch = svc?.getCharacteristic(MOCHI_CH)
            val stCh = svc?.getCharacteristic(MOCHI_STAT_CH)
            if (ch != null) {
                mediaChar = ch
                connected = true
                status = "Connected to Mochi"

                if (stCh != null) {
                    g.setCharacteristicNotification(stCh, true)
                    val desc = stCh.getDescriptor(CCCD_UUID)
                    if (desc != null) {
                        if (Build.VERSION.SDK_INT >= 33) {
                            g.writeDescriptor(desc, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                        } else {
                            @Suppress("DEPRECATION")
                            desc.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                            @Suppress("DEPRECATION")
                            g.writeDescriptor(desc)
                        }
                        return
                    }
                }
                writePayload("CMD\tSYNC")
                handler.postDelayed({ pushCurrentTrack() }, 150)
            } else {
                status = "Mochi service not found"
            }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            writePayload("CMD\tSYNC")
            handler.postDelayed({ pushCurrentTrack() }, 150)
        }

        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            if (characteristic.uuid == MOCHI_STAT_CH) {
                handleStatPacket(String(value, StandardCharsets.UTF_8))
            }
        }

        @Deprecated("Deprecated in Java")
        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            if (characteristic.uuid == MOCHI_STAT_CH) {
                @Suppress("DEPRECATION")
                val bytes = characteristic.value ?: return
                handleStatPacket(String(bytes, StandardCharsets.UTF_8))
            }
        }
    }

    private fun handleStatPacket(raw: String) {
        // Format: STAT\tspecies\tmood\thung\tplay\tlove\tangr\tfed\tsmiles
        val parts = raw.trim().split('\t')
        if (parts.size < 9 || parts[0] != "STAT") return

        petSpecies = parts[1].toIntOrNull() ?: petSpecies
        currentMood = parts[2]
        hungerPct = parts[3].toIntOrNull() ?: hungerPct
        playPct = parts[4].toIntOrNull() ?: playPct
        lovePct = parts[5].toIntOrNull() ?: lovePct
        angerPct = parts[6].toIntOrNull() ?: angerPct
        fedCount = parts[7].toIntOrNull() ?: fedCount
        smileCount = parts[8].toIntOrNull() ?: smileCount

        evaluateReminders()
    }

    private fun evaluateReminders() {
        val petName = when (petSpecies) {
            1 -> "Neko"
            2 -> "Bunny"
            3 -> "Robo"
            else -> "Mochi"
        }

        val (alertKey, title, body) = when {
            currentMood == "ANGRY" || angerPct >= 65 ->
                Triple("ANGRY", "💢 $petName is ANGRY!", "Long-press or tap Blush 3 times in the app to calm $petName down!")
            currentMood == "CRYING" ->
                Triple("CRYING", "😭 $petName is crying!", "$petName feels forgotten. Open the app to comfort and pet it.")
            currentMood == "SAD" ->
                Triple("SAD", "😢 $petName feels sad & lonely", "Spend some playtime or send a cuddle to cheer $petName up.")
            currentMood == "HUNGRY" || hungerPct <= 20 ->
                Triple("HUNGRY", "🍙 Time to feed $petName!", "Hunger is down to $hungerPct%. Tap Feed before $petName gets grumpy!")
            currentMood == "LOVE" || lovePct >= 85 ->
                Triple("LOVE", "💖 $petName is in love with you!", "Affection reached $lovePct%! Your pet adores you right now.")
            else -> return
        }

        val now = System.currentTimeMillis()
        // Notify immediately on new mood change, or repeat reminder every 10 minutes
        if (alertKey != lastAlertMood || (now - lastAlertTimeMs > 600_000L)) {
            lastAlertMood = alertKey
            lastAlertTimeMs = now
            postReminderNotification(alertKey.hashCode(), title, body)
        }
    }

    private fun createReminderChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val ch = NotificationChannel(
                REMINDER_CHANNEL_ID,
                "Pet Mood & Feeding Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Reminds you when to feed your pet or when it is angry, sad, or in love"
            }
            mgr.createNotificationChannel(ch)
        }
    }

    private fun postReminderNotification(notifId: Int, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val tapIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            notifId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, REMINDER_CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        val notif = builder
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()

        mgr.notify(notifId, notif)
    }

    private fun setupMediaSessions() {
        try {
            val mgr = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return
            sessionMgr = mgr
            val cn = ComponentName(this, MochiListener::class.java)
            mgr.removeOnActiveSessionsChangedListener(sessionsListener)
            mgr.addOnActiveSessionsChangedListener(sessionsListener, cn, handler)
            sessionsListener.onActiveSessionsChanged(mgr.getActiveSessions(cn))
        } catch (_: Exception) {
        }
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        activeController?.unregisterCallback(mediaCb)
        activeController = controllers?.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: controllers?.firstOrNull()
        activeController?.registerCallback(mediaCb, handler)
        pushCurrentTrack()
    }

    private val mediaCb = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            pushCurrentTrack()
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            pushCurrentTrack()
        }
    }

    private fun pushCurrentTrack() {
        if (!connected || !hasBtPerms()) return
        val ctrl = activeController
        val pb = ctrl?.playbackState
        val meta = ctrl?.metadata

        val stateNum = if (pb?.state == PlaybackState.STATE_PLAYING) 1 else 0
        val rawTitle = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: ""
        val rawArtist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: ""

        val title = rawTitle.replace('\t', ' ').replace('\n', ' ').trim()
        val artist = rawArtist.replace('\t', ' ').replace('\n', ' ').trim()
        val durSec = (meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L) / 1000.0
        val posSec = (pb?.position ?: 0L) / 1000.0

        writePayload("$stateNum\t$title\t$artist\t$durSec\t$posSec")
    }
}
