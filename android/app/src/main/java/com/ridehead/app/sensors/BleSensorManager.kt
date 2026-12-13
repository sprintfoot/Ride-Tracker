package com.ridehead.app.sensors

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.ridehead.app.util.AppPrefs
import android.os.ParcelUuid

/**
 * Manages BLE connections to standard Bluetooth SIG fitness sensors (heart rate,
 * cycling speed/cadence, cycling power). One GATT connection is kept per sensor
 * type so a person can have all three connected at once if they own that gear.
 */
@SuppressLint("MissingPermission") // permission presence is checked by the caller before any use
object BleSensorManager {
    private const val TAG = "BleSensorManager"

    private var scanCallback: ScanCallback? = null
    private val gattConnections = mutableMapOf<SensorType, BluetoothGatt>()

    // CSC (speed/cadence) needs the previous reading to compute deltas.
    private var lastWheelRevs: Long? = null
    private var lastWheelEventTime: Int? = null
    private var lastCrankRevs: Int? = null
    private var lastCrankEventTime: Int? = null

    private fun adapter(context: Context): BluetoothAdapter? =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    fun isBluetoothAvailable(context: Context): Boolean = adapter(context)?.isEnabled == true

    /** Scans for nearby sensors of one type for up to 8 seconds. Call stopScan() to end early. */
    fun startScan(context: Context, type: SensorType, onFound: (DiscoveredSensor) -> Unit) {
        val bleScanner = adapter(context)?.bluetoothLeScanner ?: return
        stopScan(context)

        val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid(type.serviceUuid)).build()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()

        val seenAddresses = mutableSetOf<String>()
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val device = result.device
                if (seenAddresses.add(device.address)) {
                    val name = device.name ?: "Unknown ${type.label}"
                    onFound(DiscoveredSensor(name, device.address, type))
                }
            }
            override fun onScanFailed(errorCode: Int) {
                Log.e(TAG, "Scan failed for ${type.label}: code $errorCode")
            }
        }
        scanCallback = callback
        bleScanner.startScan(listOf(filter), settings, callback)

        Handler(Looper.getMainLooper()).postDelayed({ stopScan(context) }, 8000)
    }

    fun stopScan(context: Context) {
        val bleScanner = adapter(context)?.bluetoothLeScanner ?: return
        scanCallback?.let { bleScanner.stopScan(it) }
        scanCallback = null
    }

    /** Connects to a previously-paired sensor by address. Safe to call even if a
     *  connection of that type already exists — it'll be replaced. */
    fun connect(context: Context, address: String, type: SensorType) {
        disconnect(type)
        val device = adapter(context)?.getRemoteDevice(address) ?: return
        setConnectionState(type, SensorConnectionState.CONNECTING)
        if (type == SensorType.SPEED_CADENCE) {
            lastWheelRevs = null; lastWheelEventTime = null; lastCrankRevs = null; lastCrankEventTime = null
        }
        val wheelCircumferenceMm = AppPrefs.getWheelCircumferenceMm(context)
        val gatt = device.connectGatt(context, false, SensorGattCallback(type, wheelCircumferenceMm))
        gattConnections[type] = gatt
    }

    fun disconnect(type: SensorType) {
        gattConnections[type]?.let {
            it.disconnect()
            it.close()
        }
        gattConnections.remove(type)
        setConnectionState(type, SensorConnectionState.DISCONNECTED)
    }

    fun disconnectAll() {
        SensorType.values().forEach { disconnect(it) }
    }

    /** Reconnects to whichever sensors the person has saved in Settings — called
     *  automatically when a ride starts. */
    fun connectSavedSensors(context: Context) {
        AppPrefs.getSensorAddress(context, SensorType.HEART_RATE)?.let { connect(context, it, SensorType.HEART_RATE) }
        AppPrefs.getSensorAddress(context, SensorType.SPEED_CADENCE)?.let { connect(context, it, SensorType.SPEED_CADENCE) }
        AppPrefs.getSensorAddress(context, SensorType.POWER)?.let { connect(context, it, SensorType.POWER) }
    }

    private fun setConnectionState(type: SensorType, state: SensorConnectionState) {
        when (type) {
            SensorType.HEART_RATE -> SensorRepository.updateHeartRateConnection(state)
            SensorType.SPEED_CADENCE -> SensorRepository.updateSpeedCadenceConnection(state)
            SensorType.POWER -> SensorRepository.updatePowerConnection(state)
        }
    }

    private class SensorGattCallback(private val type: SensorType, private val wheelCircumferenceMm: Double) : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothGatt.STATE_CONNECTED) {
                gatt.discoverServices()
            } else if (newState == BluetoothGatt.STATE_DISCONNECTED) {
                setConnectionState(type, SensorConnectionState.DISCONNECTED)
                gattConnections.remove(type)
                gatt.close()
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) return
            val characteristic = gatt.getService(type.serviceUuid)?.getCharacteristic(type.measurementUuid) ?: return
            gatt.setCharacteristicNotification(characteristic, true)
            val descriptor = characteristic.getDescriptor(BleUuids.CLIENT_CHARACTERISTIC_CONFIG)
            if (descriptor != null) {
                descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                gatt.writeDescriptor(descriptor)
            }
            setConnectionState(type, SensorConnectionState.CONNECTED)
        }

        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            val bytes = characteristic.value ?: return
            when (type) {
                SensorType.HEART_RATE -> parseHeartRate(bytes)
                SensorType.SPEED_CADENCE -> parseCsc(bytes)
                SensorType.POWER -> parsePower(bytes)
            }
        }

        private fun parseHeartRate(bytes: ByteArray) {
            if (bytes.isEmpty()) return
            val flags = bytes[0].toInt()
            val is16Bit = (flags and 0x01) != 0
            val bpm = if (is16Bit) {
                if (bytes.size < 3) return
                (bytes[1].toInt() and 0xFF) or ((bytes[2].toInt() and 0xFF) shl 8)
            } else {
                if (bytes.size < 2) return
                bytes[1].toInt() and 0xFF
            }
            SensorRepository.updateHeartRate(bpm)
        }

        private fun parseCsc(bytes: ByteArray) {
            if (bytes.isEmpty()) return
            val flags = bytes[0].toInt()
            val hasWheel = (flags and 0x01) != 0
            val hasCrank = (flags and 0x02) != 0
            var offset = 1

            var newSpeedKmh: Double? = SensorRepository.state.value.sensorSpeedKmh
            var newCadenceRpm: Int? = SensorRepository.state.value.cadenceRpm

            if (hasWheel && bytes.size >= offset + 6) {
                val wheelRevs = readUInt32LE(bytes, offset); offset += 4
                val wheelEventTime = readUInt16LE(bytes, offset); offset += 2

                val prevRevs = lastWheelRevs
                val prevTime = lastWheelEventTime
                if (prevRevs != null && prevTime != null) {
                    val deltaRevs = deltaU32(wheelRevs, prevRevs)
                    val deltaTicks = deltaU16(wheelEventTime, prevTime)
                    val deltaTimeS = deltaTicks / 1024.0
                    if (deltaTimeS > 0.1 && deltaTimeS < 30) { // ignore zero/absurd gaps (e.g. right after reconnect)
                        val circumferenceM = wheelCircumferenceMm / 1000.0
                        val distanceM = deltaRevs * circumferenceM
                        newSpeedKmh = (distanceM / deltaTimeS) * 3.6
                    }
                }
                lastWheelRevs = wheelRevs
                lastWheelEventTime = wheelEventTime
            }

            if (hasCrank && bytes.size >= offset + 4) {
                val crankRevs = readUInt16LE(bytes, offset); offset += 2
                val crankEventTime = readUInt16LE(bytes, offset); offset += 2

                val prevRevs = lastCrankRevs
                val prevTime = lastCrankEventTime
                if (prevRevs != null && prevTime != null) {
                    val deltaRevs = deltaU16(crankRevs, prevRevs)
                    val deltaTicks = deltaU16(crankEventTime, prevTime)
                    val deltaTimeS = deltaTicks / 1024.0
                    if (deltaTimeS > 0.1 && deltaTimeS < 30) {
                        newCadenceRpm = ((deltaRevs / deltaTimeS) * 60).toInt()
                    }
                }
                lastCrankRevs = crankRevs
                lastCrankEventTime = crankEventTime
            }

            SensorRepository.updateSpeedCadence(newCadenceRpm, newSpeedKmh)
        }

        private fun parsePower(bytes: ByteArray) {
            // Instantaneous power (signed 16-bit) always immediately follows the 2-byte
            // flags field, regardless of which optional fields are also present.
            if (bytes.size < 4) return
            val raw = (bytes[2].toInt() and 0xFF) or ((bytes[3].toInt() and 0xFF) shl 8)
            val watts = if (raw > 32767) raw - 65536 else raw // interpret as signed 16-bit
            SensorRepository.updatePower(watts)
        }

        private fun readUInt16LE(bytes: ByteArray, offset: Int): Int =
            (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

        private fun readUInt32LE(bytes: ByteArray, offset: Int): Long =
            ((bytes[offset].toLong() and 0xFF)) or
                ((bytes[offset + 1].toLong() and 0xFF) shl 8) or
                ((bytes[offset + 2].toLong() and 0xFF) shl 16) or
                ((bytes[offset + 3].toLong() and 0xFF) shl 24)

        private fun deltaU16(current: Int, previous: Int): Int {
            var d = current - previous
            if (d < 0) d += 65536
            return d
        }

        private fun deltaU32(current: Long, previous: Long): Long {
            var d = current - previous
            if (d < 0) d += 4294967296L
            return d
        }
    }
}
