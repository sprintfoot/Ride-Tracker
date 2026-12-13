package com.ridehead.app.sensors

import java.util.UUID

/** These are official Bluetooth SIG "assigned numbers" — every compliant heart rate
 *  strap, cadence sensor, and power meter on the market uses these exact identifiers,
 *  regardless of brand. Nothing proprietary or reverse-engineered here. */
object BleUuids {
    private fun sig(shortUuid: String): UUID = UUID.fromString("0000$shortUuid-0000-1000-8000-00805f9b34fb")

    val HEART_RATE_SERVICE: UUID = sig("180D")
    val HEART_RATE_MEASUREMENT: UUID = sig("2A37")

    val CSC_SERVICE: UUID = sig("1816") // Cycling Speed & Cadence
    val CSC_MEASUREMENT: UUID = sig("2A5B")

    val POWER_SERVICE: UUID = sig("1818") // Cycling Power
    val POWER_MEASUREMENT: UUID = sig("2A63")

    val CLIENT_CHARACTERISTIC_CONFIG: UUID = sig("2902") // needed to enable notifications
}

enum class SensorType(val label: String, val serviceUuid: UUID, val measurementUuid: UUID) {
    HEART_RATE("Heart Rate Monitor", BleUuids.HEART_RATE_SERVICE, BleUuids.HEART_RATE_MEASUREMENT),
    SPEED_CADENCE("Speed/Cadence Sensor", BleUuids.CSC_SERVICE, BleUuids.CSC_MEASUREMENT),
    POWER("Power Meter", BleUuids.POWER_SERVICE, BleUuids.POWER_MEASUREMENT)
}

data class DiscoveredSensor(val name: String, val address: String, val type: SensorType)
