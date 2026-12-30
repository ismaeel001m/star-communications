package com.starcommunications.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.starcommunications.app.protocol.RoomQr
import com.starcommunications.app.ui.StarScreen
import com.starcommunications.app.ui.theme.StarTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            StarTheme {
                val viewModel: StarViewModel = viewModel()
                val state by viewModel.uiState.collectAsState()
                val context = LocalContext.current
                var pendingQrJoin by rememberSaveable { mutableStateOf<String?>(null) }

                val wifiPermission = {
                    if (Build.VERSION.SDK_INT >= 33) {
                        Manifest.permission.NEARBY_WIFI_DEVICES
                    } else {
                        Manifest.permission.ACCESS_FINE_LOCATION
                    }
                }
                val hasWifiPermission = {
                    Build.VERSION.SDK_INT < 29 ||
                        context.checkSelfPermission(wifiPermission()) == PackageManager.PERMISSION_GRANTED
                }
                val needsNotificationPermission = {
                    Build.VERSION.SDK_INT >= 33 &&
                        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                        PackageManager.PERMISSION_GRANTED
                }
                val openOrJoin: (String?) -> Unit = { scannedRoom ->
                    pendingQrJoin = null
                    if (scannedRoom != null) {
                        viewModel.joinRoomFromQr(scannedRoom)
                    } else {
                        viewModel.openRoom()
                    }
                }

                val notificationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) {
                    // Open the room even if notifications are denied. The
                    // foreground service still keeps the room alive.
                    openOrJoin(pendingQrJoin)
                }

                val wifiPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) {
                    // Continue with the same-Wi-Fi fallback if Wi-Fi access is denied.
                    val scannedRoom = pendingQrJoin
                    if (needsNotificationPermission()) {
                        pendingQrJoin = scannedRoom
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        openOrJoin(scannedRoom)
                    }
                }

                val continueOpen: (String?) -> Unit = { scannedRoom ->
                    val payload = scannedRoom?.let { RoomQr.parsePayload(it) }
                    val needsHotspot = payload?.hotspot != null && Build.VERSION.SDK_INT >= 29
                    if (needsHotspot && !hasWifiPermission()) {
                        pendingQrJoin = scannedRoom
                        wifiPermissionLauncher.launch(wifiPermission())
                    } else if (needsNotificationPermission()) {
                        pendingQrJoin = scannedRoom
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        openOrJoin(scannedRoom)
                    }
                }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    val scannedRoom = pendingQrJoin
                    pendingQrJoin = null
                    if (granted) {
                        continueOpen(scannedRoom)
                    } else {
                        viewModel.onLocalNetworkPermissionDenied()
                    }
                }

                val shareWifiPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) {
                    viewModel.prepareQrShare()
                }

                val needsLocalNetworkPermission = {
                    // Android 17 (API 37) blocks LAN sockets for apps that
                    // target API 37 until the user grants this permission.
                    // Android 16 and older grant it with INTERNET.
                    Build.VERSION.SDK_INT >= 37 &&
                        context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) !=
                        PackageManager.PERMISSION_GRANTED
                }

                StarScreen(
                    state = state,
                    onDisplayNameChange = viewModel::onDisplayNameChange,
                    onRoomCodeChange = viewModel::onRoomCodeChange,
                    onOpenRoom = {
                        if (needsLocalNetworkPermission()) {
                            pendingQrJoin = null
                            permissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                        } else {
                            continueOpen(null)
                        }
                    },
                    onCloseRoom = viewModel::closeRoom,
                    onSend = viewModel::sendMessage,
                    onSendFile = viewModel::sendFile,
                    onClearHistory = viewModel::clearHistory,
                    onSetPeerVerified = viewModel::setPeerVerified,
                    onOpenAppSettings = { openAppSettings(context) },
                    onPrepareQrShare = {
                        if (Build.VERSION.SDK_INT >= 29 && !hasWifiPermission()) {
                            shareWifiPermissionLauncher.launch(wifiPermission())
                        } else {
                            viewModel.prepareQrShare()
                        }
                    },
                    onDismissQrShare = viewModel::dismissQrShare,
                    onQrScanned = { contents ->
                        if (needsLocalNetworkPermission()) {
                            if (viewModel.stageScannedRoom(contents)) {
                                pendingQrJoin = contents
                                permissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                            }
                        } else {
                            continueOpen(contents)
                        }
                    },
                    onOpenDownloadPage = { openDownloadPage(context) },
                )
            }
        }
    }

    private fun openDownloadPage(context: Context) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(UpdateChecker.DOWNLOAD_PAGE_URL))
        runCatching { context.startActivity(intent) }
    }

    private fun openAppSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        )
        runCatching { context.startActivity(intent) }
    }
}
