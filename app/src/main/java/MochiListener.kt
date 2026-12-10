package com.mochi.companion

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.ComponentName
import android.content.Context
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
        @Volatile
        var status: String = "Starting…"

        val MOCHI_SVC: UUID = UUID.fromString("4d6f6368-6900-4f4b-8000-000000000001")
        val MOCHI_CH: UUID = UUID.fromString("4d6f6368-6900-4f4b-8000-000000000002")
    }

    private val handler = Handler(Looper.getMainLooper())
    private var btAdapter: BluetoothAdapter? = null
    private var gatt: BluetoothGatt? = null
    private var mediaChar: BluetoothGattCharacteristic? = null
    private var scanning = false
    private var connected = false

    private var sessionMgr: MediaSessionManager? = null
    private var activeController: MediaController? = null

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

        override fun onServicesDiscovered(g: BluetoothGatt, st: Int) {
            val svc = g.getService(MOCHI_SVC)
            val ch = svc?.getCharacteristic(MOCHI_CH)
            if (ch != null) {
                mediaChar = ch
                connected = true
                status = "Connected to Mochi"
                pushCurrentTrack()
            } else {
                status = "Mochi service not found"
            }
        }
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

    @SuppressLint("MissingPermission")
    private fun pushCurrentTrack() {
        val g = gatt ?: return
        val ch = mediaChar ?: return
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

        val payload = "$stateNum\t$title\t$artist\t$durSec\t$posSec"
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
}
