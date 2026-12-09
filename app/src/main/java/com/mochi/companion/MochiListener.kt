package com.mochi.companion

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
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
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import java.util.UUID

/**
 * Watches whatever music app is playing (needs notification access), and sends
 * "state<TAB>title<TAB>artist<TAB>durationSec<TAB>positionSec" to Mochi over BLE.
 */
@SuppressLint("MissingPermission")
class MochiListener : NotificationListenerService() {

    companion object {
        @Volatile var status = "Waiting for notification access"
        @Volatile var instance: MochiListener? = null
        val SVC: UUID = UUID.fromString("4d6f6368-6900-4f4b-8000-000000000001")
        val CH: UUID = UUID.fromString("4d6f6368-6900-4f4b-8000-000000000002")
    }

    private val h = Handler(Looper.getMainLooper())
    private var gatt: BluetoothGatt? = null
    private var ch: BluetoothGattCharacteristic? = null
    private var scanning = false
    private var writing = false
    private var pending: String? = null
    private var controllers: List<MediaController> = emptyList()
    private val callbacks = HashMap<MediaController, MediaController.Callback>()

    private val sessionsListener =
        MediaSessionManager.OnActiveSessionsChangedListener { list -> attach(list ?: emptyList()) }

    // ---------- lifecycle ----------
    override fun onListenerConnected() {
        instance = this
        status = "Starting…"
        try {
            val msm = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            val cn = ComponentName(this, MochiListener::class.java)
            msm.addOnActiveSessionsChangedListener(sessionsListener, cn)
            attach(msm.getActiveSessions(cn))
        } catch (e: SecurityException) {
            status = "Allow notification access"
        }
        h.removeCallbacks(loop)
        h.post(loop)
    }

    override fun onListenerDisconnected() {
        h.removeCallbacks(loop)
        stopScan()
        closeGatt()
        instance = null
    }

    private val loop = object : Runnable {
        override fun run() {
            if (gatt == null && !scanning) startScan()
            else if (ch != null) push()   // heartbeat keeps the progress bar in sync
            h.postDelayed(this, 6000)
        }
    }

    fun reconnect() {
        stopScan()
        closeGatt()
        startScan()
    }

    // ---------- media sessions ----------
    private fun attach(list: List<MediaController>) {
        for ((c, cb) in callbacks) try { c.unregisterCallback(cb) } catch (_: Exception) {}
        callbacks.clear()
        controllers = list
        for (c in list) {
            val cb = object : MediaController.Callback() {
                override fun onMetadataChanged(metadata: MediaMetadata?) { push() }
                override fun onPlaybackStateChanged(state: PlaybackState?) { push() }
            }
            c.registerCallback(cb, h)
            callbacks[c] = cb
        }
        push()
    }

    private fun clean(s: String?, max: Int) =
        (s ?: "").replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').take(max)

    private fun push() {
        val c = controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: controllers.firstOrNull()
        val md = c?.metadata
        val ps = c?.playbackState
        val title = clean(md?.getString(MediaMetadata.METADATA_KEY_TITLE), 70)
        val artist = clean(
            md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST), 40
        )
        val durSec = ((md?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L).coerceAtLeast(0L)) / 1000
        val playing = ps?.state == PlaybackState.STATE_PLAYING
        var posMs = ps?.position ?: 0L
        if (playing && ps != null) {
            posMs += ((SystemClock.elapsedRealtime() - ps.lastPositionUpdateTime) * ps.playbackSpeed).toLong()
        }
        val posSec = posMs.coerceAtLeast(0L) / 1000
        send("${if (playing) 1 else 0}\t$title\t$artist\t$durSec\t$posSec")
    }

    // ---------- BLE ----------
    private fun hasPerm(): Boolean =
        if (Build.VERSION.SDK_INT >= 31)
            checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        else checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private val scanCb = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            if (gatt != null) return
            stopScan()
            status = "Found Mochi, connecting…"
            gatt = result.device.connectGatt(this@MochiListener, false, gcb, BluetoothDevice.TRANSPORT_LE)
        }
        override fun onScanFailed(errorCode: Int) {
            scanning = false
            status = "Scan failed ($errorCode)"
        }
    }

    private fun startScan() {
        val adapter = (getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
        if (adapter == null || !adapter.isEnabled) { status = "Turn Bluetooth on"; return }
        if (!hasPerm()) { status = "Tap “1. Allow Bluetooth” in the app"; return }
        val scanner = adapter.bluetoothLeScanner ?: return
        val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid(SVC)).build()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_BALANCED).build()
        scanning = true
        status = "Looking for Mochi…"
        scanner.startScan(listOf(filter), settings, scanCb)
        h.postDelayed({ stopScan() }, 15000)
    }

    private fun stopScan() {
        if (!scanning) return
        scanning = false
        try {
            (getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager)
                .adapter?.bluetoothLeScanner?.stopScan(scanCb)
        } catch (_: Exception) {}
    }

    private fun closeGatt() {
        try { gatt?.close() } catch (_: Exception) {}
        gatt = null
        ch = null
        writing = false
    }

    private val gcb = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, st: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                status = "Connected, setting up…"
                g.requestMtu(185)
            } else {
                status = "Disconnected, searching again…"
                h.post { closeGatt() }
            }
        }
        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, st: Int) { g.discoverServices() }
        override fun onServicesDiscovered(g: BluetoothGatt, st: Int) {
            ch = g.getService(SVC)?.getCharacteristic(CH)
            if (ch == null) { status = "Mochi service not found"; return }
            status = "Connected to Mochi"
            writing = false
            h.post { push() }
        }
        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, st: Int) {
            writing = false
            h.post { flush() }
        }
    }

    private fun send(p: String) { pending = p; flush() }

    @Suppress("DEPRECATION")
    private fun flush() {
        val g = gatt; val c = ch; val p = pending
        if (g == null || c == null || p == null || writing) return
        pending = null
        val bytes = p.toByteArray(Charsets.UTF_8)
        writing = true
        val ok = if (Build.VERSION.SDK_INT >= 33) {
            g.writeCharacteristic(c, bytes, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothStatusCodes.SUCCESS
        } else {
            c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            c.value = bytes
            g.writeCharacteristic(c)
        }
        if (!ok) writing = false
    }
}
