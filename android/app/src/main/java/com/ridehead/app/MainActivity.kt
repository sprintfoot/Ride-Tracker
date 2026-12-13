package com.ridehead.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ridehead.app.ui.RideheadNavHost
import com.ridehead.app.ui.theme.RideheadTheme

class MainActivity : ComponentActivity() {

    private var onFineLocationResult: ((Boolean) -> Unit)? = null
    private var onBackgroundLocationResult: ((Boolean) -> Unit)? = null

    private val requestFineLocation = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true
        onFineLocationResult?.invoke(granted)
    }

    private val requestBackgroundLocation = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> onBackgroundLocationResult?.invoke(granted) }

    private val requestNotifications = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    private val requestActivityRecognition = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    private val requestBluetoothPermissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        // Needed for the step-counter sensor (used by the step challenge feature) on Android 10+.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION)
                != PackageManager.PERMISSION_GRANTED
            ) {
                requestActivityRecognition.launch(Manifest.permission.ACTIVITY_RECOGNITION)
            }
        }

        // Needed to scan for and connect to BLE fitness sensors (heart rate, cadence, power) on Android 12+.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val needsScan = ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED
            val needsConnect = ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
            if (needsScan || needsConnect) {
                requestBluetoothPermissions.launch(arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT))
            }
        }

        setContent {
            RideheadTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    var permissionState by remember { mutableStateOf(checkAllPermissionsGranted()) }

                    if (permissionState) {
                        RideheadNavHost()
                    } else {
                        PermissionGate(
                            onGrantClick = {
                                requestLocationPermissions { fineGranted ->
                                    if (fineGranted) {
                                        requestBackgroundLocationIfNeeded {
                                            permissionState = checkAllPermissionsGranted()
                                        }
                                    } else {
                                        permissionState = checkAllPermissionsGranted()
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    private fun checkAllPermissionsGranted(): Boolean {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        return fine // background location is requested but not strictly required to use the app in foreground
    }

    private fun requestLocationPermissions(callback: (Boolean) -> Unit) {
        onFineLocationResult = callback
        requestFineLocation.launch(
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        )
    }

    private fun requestBackgroundLocationIfNeeded(after: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val granted = ContextCompat.checkSelfPermission(
                this, Manifest.permission.ACCESS_BACKGROUND_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                onBackgroundLocationResult = { after() }
                requestBackgroundLocation.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                return
            }
        }
        after()
    }
}

@Composable
fun PermissionGate(onGrantClick: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("🚴", fontSize = 48.sp)
        Spacer(Modifier.height(16.dp))
        Text(
            "Ridehead needs location access to track your rides — including \"Allow all the time\" so recording keeps working if your screen locks or you switch apps.",
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onGrantClick) { Text("Grant Location Access") }
    }
}
