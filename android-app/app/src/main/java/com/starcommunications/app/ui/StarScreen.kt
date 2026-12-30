package com.starcommunications.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.starcommunications.app.BuildConfig
import com.starcommunications.app.R
import com.starcommunications.app.StarUiState
import com.starcommunications.app.model.ChatMessage
import com.starcommunications.app.model.FileMessage
import com.starcommunications.app.model.PeerDevice
import com.starcommunications.app.model.PeerStatus
import com.starcommunications.app.model.RoomState
import com.starcommunications.app.protocol.Protocol
import com.starcommunications.app.protocol.RoomQr
import com.starcommunications.app.protocol.RoomRules
import com.starcommunications.app.ui.theme.StarAmber
import com.starcommunications.app.ui.theme.StarBlack
import com.starcommunications.app.ui.theme.StarGreen
import com.starcommunications.app.ui.theme.StarLine
import com.starcommunications.app.ui.theme.StarMuted
import com.starcommunications.app.ui.theme.StarOrange
import com.starcommunications.app.ui.theme.StarPanel
import com.starcommunications.app.ui.theme.StarRed
import com.starcommunications.app.ui.theme.StarText
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TIME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.getDefault())

private fun formatTimestamp(epochMs: Long): String =
    runCatching {
        TIME_FORMATTER.withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(epochMs))
    }.getOrDefault("--:--")

@Composable
fun StarScreen(
    state: StarUiState,
    onDisplayNameChange: (String) -> Unit,
    onRoomCodeChange: (String) -> Unit,
    onOpenRoom: () -> Unit,
    onCloseRoom: () -> Unit,
    onSend: (String) -> Unit,
    onSendFile: (Uri) -> Unit,
    onClearHistory: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onPrepareQrShare: () -> Unit,
    onDismissQrShare: () -> Unit,
    onQrScanned: (String) -> Unit,
    onSetPeerVerified: (String, Boolean) -> Unit,
    onOpenDownloadPage: () -> Unit,
) {
    var showClearDialog by rememberSaveable { mutableStateOf(false) }
    var scanNotice by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraBlocked by rememberSaveable { mutableStateOf(false) }
    var selectedPeer by remember { mutableStateOf<PeerDevice?>(null) }
    val context = LocalContext.current
    val scanLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
        val contents = result.contents
        if (!contents.isNullOrBlank()) {
            scanNotice = null
            cameraBlocked = false
            onQrScanned(contents)
        }
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            scanNotice = null
            cameraBlocked = false
            scanLauncher.launch(qrScanOptions())
        } else {
            cameraBlocked = true
            scanNotice = "Camera permission is needed to scan a room QR code. Allow Camera when asked, or enable it in app settings."
        }
    }
    val startScan: () -> Unit = {
        if (context.checkSelfPermission(Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            scanNotice = null
            cameraBlocked = false
            scanLauncher.launch(qrScanOptions())
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onSendFile(uri)
    }
    val listState = rememberLazyListState()
    val lastMessageId = state.messages.lastOrNull()?.id

    // Items before the messages are: room panel, log header.
    LaunchedEffect(lastMessageId) {
        if (lastMessageId != null) {
            listState.animateScrollToItem(2 + state.messages.lastIndex)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(StarBlack),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding(),
        ) {
            BrandHeader(room = state.room)

            state.updateVersion?.let { version ->
                UpdateBanner(version = version, onOpenDownloadPage = onOpenDownloadPage)
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "room-panel") {
                    RoomPanel(
                        state = state,
                        onDisplayNameChange = onDisplayNameChange,
                        onRoomCodeChange = { value ->
                            scanNotice = null
                            onRoomCodeChange(value)
                        },
                        onOpenRoom = onOpenRoom,
                        onCloseRoom = onCloseRoom,
                        onOpenAppSettings = onOpenAppSettings,
                        onShowQr = {
                            scanNotice = null
                            onPrepareQrShare()
                        },
                        onScanQr = startScan,
                        notice = scanNotice ?: state.fileNotice,
                        showNoticeSettings = cameraBlocked,
                        verifiedPeerIds = state.verifiedPeerIds,
                        localDisplayName = state.activeDisplayName,
                        onSelectPeer = { peer -> selectedPeer = peer },
                    )
                }
                item(key = "room-log-header") {
                    RoomLogHeader(
                        roomCode = state.activeRoomCode.ifEmpty { "..." },
                        count = state.messages.size,
                        onClear = { showClearDialog = true },
                    )
                }
                if (state.messages.isEmpty()) {
                    item(key = "empty-log") {
                        EmptyLog(roomRunning = state.room.running)
                    }
                } else {
                    items(items = state.messages, key = { it.id }) { message ->
                        MessageCard(message = message)
                    }
                }
                item(key = "footer") {
                    AppFooter()
                }
            }

            MessageComposer(
                enabled = state.activeRoomTag.isNotEmpty(),
                fileEnabled = state.room.running && !state.sendingFile,
                onSend = onSend,
                onPickFile = { filePicker.launch(arrayOf("*/*")) },
            )
        }

        ScanlineOverlay(modifier = Modifier.fillMaxSize())
    }

    if (showClearDialog) {
        ClearHistoryDialog(
            onConfirm = {
                showClearDialog = false
                onClearHistory()
            },
            onDismiss = { showClearDialog = false },
        )
    }

    state.qrSharePayload?.let { payload ->
        RoomQrDialog(
            roomCode = state.activeRoomCode.ifEmpty { state.roomCodeDraft },
            payload = payload,
            notice = state.qrShareNotice,
            onDismiss = onDismissQrShare,
        )
    }

    selectedPeer?.let { peer ->
        PeerVerifyDialog(
            peer = peer,
            verified = peer.deviceId in state.verifiedPeerIds,
            nameConflict = (state.room.connected + state.room.found).any { it != peer && it.displayName.equals(peer.displayName, ignoreCase = true) } ||
                peer.displayName.equals(state.activeDisplayName, ignoreCase = true),
            onVerify = { verified ->
                onSetPeerVerified(peer.deviceId, verified)
                selectedPeer = null
            },
            onDismiss = { selectedPeer = null },
        )
    }
}

@Composable
private fun UpdateBanner(version: String, onOpenDownloadPage: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1A0F07))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(
            text = "NEW TEST BUILD $version AVAILABLE",
            style = MaterialTheme.typography.titleSmall,
            color = StarOrange,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "A newer test build is on the site. Open the download page to get it.",
            style = MaterialTheme.typography.bodySmall,
            color = StarMuted,
        )
        Spacer(Modifier.height(8.dp))
        StarButton(
            text = "OPEN DOWNLOAD PAGE",
            onClick = onOpenDownloadPage,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(StarLine),
    )
}

@Composable
private fun BrandHeader(room: RoomState) {
    // Keep the full brand name on narrow 320-360 dp phones.
    val widthDp = LocalConfiguration.current.screenWidthDp
    val compact = widthDp < 380
    val veryCompact = widthDp < 340
    val horizontalPadding = if (compact) 10.dp else 14.dp
    val logoSize = if (compact) 40.dp else 46.dp
    val logoGap = if (compact) 8.dp else 10.dp
    val titleSize = when {
        veryCompact -> 9.sp
        compact -> 10.sp
        else -> 12.sp
    }
    val titleLineHeight = when {
        veryCompact -> 13.sp
        compact -> 14.sp
        else -> 16.sp
    }
    val taglineSize = if (compact) 6.sp else 7.sp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF090706)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = horizontalPadding, end = horizontalPadding, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val logoShape = RoundedCornerShape(3.dp)
            Image(
                painter = painterResource(id = R.drawable.star_logo),
                contentDescription = "STAR COMMUNICATIONS logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(logoSize)
                    .clip(logoShape)
                    .border(1.dp, StarLine, logoShape),
            )
            Spacer(Modifier.width(logoGap))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "STAR COMMUNICATIONS",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = titleSize,
                        lineHeight = titleLineHeight,
                        letterSpacing = 0.2.sp,
                    ),
                    color = StarOrange,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "CONNECT LOCALLY. COMMUNICATE FREELY.",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = taglineSize,
                        lineHeight = 10.sp,
                        letterSpacing = 0.1.sp,
                    ),
                    color = StarMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            StatusPill(room = room)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(StarLine),
        )
    }
}

@Composable
private fun StatusPill(room: RoomState) {
    val label: String
    val color: Color
    when {
        !room.running -> {
            label = "OFFLINE"
            color = StarMuted
        }

        room.connected.isNotEmpty() -> {
            label = "LINKED ${room.connected.size}"
            color = StarGreen
        }

        else -> {
            label = "SCANNING"
            color = StarOrange
        }
    }

    val shape = RoundedCornerShape(2.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(color.copy(alpha = 0.10f))
            .border(1.dp, color.copy(alpha = 0.55f), shape)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(6.dp)
                .background(color, CircleShape),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 10.sp),
            color = color,
            maxLines = 1,
        )
    }
}

@Composable
private fun RoomPanel(
    state: StarUiState,
    onDisplayNameChange: (String) -> Unit,
    onRoomCodeChange: (String) -> Unit,
    onOpenRoom: () -> Unit,
    onCloseRoom: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onShowQr: () -> Unit,
    onScanQr: () -> Unit,
    notice: String?,
    showNoticeSettings: Boolean,
    verifiedPeerIds: Set<String>,
    localDisplayName: String,
    onSelectPeer: (PeerDevice) -> Unit,
) {
    val room = state.room
    val setupError = state.setupError
    val shape = RoundedCornerShape(4.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(StarPanel)
            .border(1.dp, if (room.running) StarOrange.copy(alpha = 0.75f) else StarLine, shape)
            .padding(14.dp),
    ) {
        if (!room.running) {
            PanelHeading(index = "01", title = "LOCAL ROOM")
            Spacer(Modifier.height(8.dp))
            Text(
                text = "No internet. No account. Messages are encrypted with the room key. Message history is encrypted on this device. Devices on the same Wi-Fi or hotspot find each other here.",
                style = MaterialTheme.typography.bodyMedium,
                color = StarMuted,
            )
            Spacer(Modifier.height(14.dp))

            PixelField(
                label = "DEVICE NAME",
                value = state.displayNameDraft,
                onValueChange = onDisplayNameChange,
                placeholder = "STAR-1234",
                supporting = "Shown on linked devices. Up to 24 characters.",
                keyboardCapitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next,
            )
            Spacer(Modifier.height(10.dp))
            PixelField(
                label = "ROOM KEY",
                value = state.roomCodeDraft,
                onValueChange = onRoomCodeChange,
                placeholder = RoomRules.DEFAULT_ROOM,
                supporting = "Use the same key on every device. 3-24 chars: A-Z, 0-9, space, - or _. A longer key is safer.",
                keyboardCapitalization = KeyboardCapitalization.Characters,
                imeAction = ImeAction.Done,
                onImeAction = onOpenRoom,
            )

            val message = setupError ?: room.warning
            if (message != null) {
                Spacer(Modifier.height(10.dp))
                NoticeText(text = message, color = StarRed)
            }

            Spacer(Modifier.height(14.dp))
            StarButton(
                text = if (state.loading) "OPENING..." else "OPEN ROOM",
                onClick = onOpenRoom,
                enabled = !state.loading,
                modifier = Modifier.fillMaxWidth(),
            )
            if (state.localNetworkBlocked) {
                Spacer(Modifier.height(8.dp))
                StarButton(
                    text = "APP SETTINGS",
                    onClick = onOpenAppSettings,
                    filled = false,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StarButton(
                    text = "SHOW QR",
                    onClick = onShowQr,
                    filled = false,
                    enabled = !state.loading,
                    modifier = Modifier.weight(1f),
                )
                StarButton(
                    text = "SCAN QR",
                    onClick = onScanQr,
                    filled = false,
                    enabled = !state.loading,
                    modifier = Modifier.weight(1f),
                )
            }
            if (notice != null) {
                Spacer(Modifier.height(8.dp))
                NoticeText(text = notice, color = StarAmber)
            }
            if (showNoticeSettings) {
                Spacer(Modifier.height(8.dp))
                StarButton(
                    text = "APP SETTINGS",
                    onClick = onOpenAppSettings,
                    filled = false,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .background(StarGreen, CircleShape),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "ROOM OPEN",
                            style = MaterialTheme.typography.titleMedium,
                            color = StarOrange,
                            maxLines = 1,
                        )
                        Text(
                            text = "ON THIS WI-FI OR HOTSPOT",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 8.sp,
                                lineHeight = 11.sp,
                            ),
                            color = StarMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                StarButton(
                    text = "CLOSE",
                    onClick = onCloseRoom,
                    filled = false,
                )
            }

            Spacer(Modifier.height(12.dp))
            InfoRow(label = "ROOM KEY", value = state.activeRoomCode)
            InfoRow(label = "ROOM TAG", value = room.roomTag)
            val localAddress = room.localAddresses.firstOrNull()
                ?.let { "$it:${room.listeningPort}" }
                ?: "No Wi-Fi address found"
            InfoRow(
                label = "THIS DEVICE",
                value = "${state.activeDisplayName} · $localAddress",
            )
            InfoRow(
                label = "IDENTITY CODE",
                value = state.localVerifyCode.ifEmpty { "..." },
            )

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StarButton(
                    text = "SHOW QR",
                    onClick = onShowQr,
                    filled = false,
                    enabled = !state.loading,
                    modifier = Modifier.weight(1f),
                )
                StarButton(
                    text = "SCAN QR",
                    onClick = onScanQr,
                    filled = false,
                    enabled = !state.loading,
                    modifier = Modifier.weight(1f),
                )
            }
            if (setupError != null) {
                Spacer(Modifier.height(8.dp))
                NoticeText(text = setupError, color = StarRed)
            }
            if (notice != null) {
                Spacer(Modifier.height(8.dp))
                NoticeText(text = notice, color = StarAmber)
            }
            if (showNoticeSettings) {
                Spacer(Modifier.height(8.dp))
                StarButton(
                    text = "APP SETTINGS",
                    onClick = onOpenAppSettings,
                    filled = false,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (room.warning != null) {
                Spacer(Modifier.height(8.dp))
                NoticeText(text = room.warning, color = StarAmber)
            }

            Spacer(Modifier.height(12.dp))
            DeviceList(
                room = room,
                verifiedPeerIds = verifiedPeerIds,
                localDisplayName = localDisplayName,
                onSelectPeer = onSelectPeer,
            )
        }
    }
}

@Composable
private fun PixelField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    supporting: String,
    keyboardCapitalization: KeyboardCapitalization = KeyboardCapitalization.Words,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: (() -> Unit)? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                color = StarOrange,
            )
        },
        placeholder = {
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodyMedium,
                color = StarMuted.copy(alpha = 0.55f),
            )
        },
        supportingText = {
            Text(
                text = supporting,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 15.sp),
                color = StarMuted,
            )
        },
        textStyle = MaterialTheme.typography.bodyLarge.copy(
            color = StarText,
            fontWeight = FontWeight.Medium,
        ),
        singleLine = true,
        shape = RoundedCornerShape(2.dp),
        keyboardOptions = KeyboardOptions(
            capitalization = keyboardCapitalization,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Text,
            imeAction = imeAction,
        ),
        keyboardActions = KeyboardActions(onDone = { onImeAction?.invoke() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = StarText,
            unfocusedTextColor = StarText,
            focusedContainerColor = Color(0xFF0A0807),
            unfocusedContainerColor = Color(0xFF0A0807),
            cursorColor = StarOrange,
            focusedBorderColor = StarOrange,
            unfocusedBorderColor = StarLine,
            focusedLabelColor = StarOrange,
            unfocusedLabelColor = StarMuted,
        ),
    )
}

@Composable
private fun PanelHeading(index: String, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .border(1.dp, StarOrange.copy(alpha = 0.6f), RoundedCornerShape(2.dp))
                .padding(horizontal = 5.dp, vertical = 2.dp),
        ) {
            Text(
                text = index,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 10.sp),
                color = StarOrange,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = StarOrange,
            maxLines = 1,
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 14.sp),
            color = StarMuted,
            modifier = Modifier.width(86.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = StarText,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun DeviceList(
    room: RoomState,
    verifiedPeerIds: Set<String>,
    localDisplayName: String,
    onSelectPeer: (PeerDevice) -> Unit,
) {
    Text(
        text = "LOCAL DEVICES · ${room.connected.size} LINKED · ${room.found.size} FOUND",
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 12.sp),
        color = StarMuted,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    Spacer(Modifier.height(6.dp))

    val peers = room.connected + room.found
    if (peers.isEmpty()) {
        Text(
            text = "Scanning this Wi-Fi or hotspot... Open STAR on another device, use the same room key, then open its room.",
            style = MaterialTheme.typography.bodySmall,
            color = StarMuted,
        )
    } else {
        peers.forEach { peer ->
            val conflict = peers.any { it != peer && it.displayName.equals(peer.displayName, ignoreCase = true) } ||
                peer.displayName.equals(localDisplayName, ignoreCase = true)
            PeerRow(
                peer = peer,
                verified = peer.deviceId in verifiedPeerIds,
                nameConflict = conflict,
                onSelect = onSelectPeer,
            )
        }
    }
}

@Composable
private fun PeerRow(
    peer: PeerDevice,
    verified: Boolean,
    nameConflict: Boolean,
    onSelect: (PeerDevice) -> Unit,
) {
    val linked = peer.status == PeerStatus.LINKED
    val color = if (linked) StarGreen else StarAmber
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect(peer) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(7.dp)
                .background(color, CircleShape),
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = peer.displayName,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = StarText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${peer.host}:${peer.tcpPort}",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                color = StarMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "CODE ${peer.verifyCode}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.5.sp),
                color = StarMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = if (linked) "LINKED" else "FOUND",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                color = color,
                maxLines = 1,
            )
            Text(
                text = when {
                    nameConflict -> "NAME CONFLICT"
                    verified -> "VERIFIED"
                    else -> "UNVERIFIED"
                },
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.5.sp),
                color = when {
                    nameConflict -> StarRed
                    verified -> StarGreen
                    else -> StarAmber
                },
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PeerVerifyDialog(
    peer: PeerDevice,
    verified: Boolean,
    nameConflict: Boolean,
    onVerify: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StarPanel,
        shape = RoundedCornerShape(4.dp),
        title = {
            Text(
                text = "VERIFY DEVICE",
                style = MaterialTheme.typography.titleMedium,
                color = StarOrange,
            )
        },
        text = {
            Column {
                Text(
                    text = peer.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = StarText,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "ID ${peer.deviceId}",
                    style = MaterialTheme.typography.bodySmall,
                    color = StarMuted,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "IDENTITY CODE ${peer.verifyCode}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = StarOrange,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Compare this code with the IDENTITY CODE on that device. Mark it verified only if the codes match.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StarMuted,
                )
                if (nameConflict) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "This display name is also used by another device or by you. Check the code before trusting it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StarRed,
                    )
                }
            }
        },
        confirmButton = {
            StarButton(
                text = if (verified) "REMOVE VERIFIED" else "MARK VERIFIED",
                onClick = { onVerify(!verified) },
                filled = !verified,
            )
        },
        dismissButton = {
            StarButton(text = "CLOSE", onClick = onDismiss, filled = false)
        },
    )
}

@Composable
private fun RoomLogHeader(roomCode: String, count: Int, onClear: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "ROOM LOG",
                style = MaterialTheme.typography.titleMedium,
                color = StarOrange,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "KEY $roomCode · $count ${if (count == 1) "MESSAGE" else "MESSAGES"}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 11.sp),
                color = StarMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (count > 0) {
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(2.dp))
                    .clickable(role = Role.Button, onClick = onClear)
                    .defaultMinSize(minHeight = 44.dp)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "CLEAR LOCAL",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                    color = StarMuted,
                )
            }
        }
    }
}

@Composable
private fun EmptyLog(roomRunning: Boolean) {
    val shape = RoundedCornerShape(3.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(StarPanel)
            .border(1.dp, StarLine, shape)
            .clip(shape)
            .padding(horizontal = 18.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "NO MESSAGES HERE YET",
            style = MaterialTheme.typography.titleSmall,
            color = StarAmber,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (roomRunning) {
                "The room is open. New messages from linked devices show up here."
            } else {
                "Type below to save a local message. Open the room to link nearby devices."
            },
            style = MaterialTheme.typography.bodySmall,
            color = StarMuted,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun MessageCard(message: ChatMessage) {
    val mine = message.isMine
    val file = FileMessage.decode(message.text)
    val shape = RoundedCornerShape(3.dp)
    val borderColor = if (mine) StarOrange.copy(alpha = 0.6f) else StarLine
    val background = if (mine) Color(0xFF1A0F07) else StarPanel
    val meta = if (file != null) {
        when {
            !mine -> "RECEIVED · SAVED TO ${if (Build.VERSION.SDK_INT >= 29) "DOWNLOADS" else "APP STORAGE"}"
            message.sentTo > 0 ->
                "SENT TO ${message.sentTo} ${if (message.sentTo == 1) "LINK" else "LINKS"} · FILE"
            else -> "SAVED HERE · NOT SENT"
        }
    } else {
        when {
            mine && message.sentTo > 0 ->
                "SENT TO ${message.sentTo} ${if (message.sentTo == 1) "LINK" else "LINKS"} · SAVED ENCRYPTED"

            mine -> "SAVED HERE · ENCRYPTED"
            else -> "RECEIVED · SAVED ENCRYPTED"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(background)
            .border(1.dp, borderColor, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (mine) "YOU" else message.senderName.uppercase(Locale.getDefault()),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 12.sp),
                color = if (mine) StarOrange else StarAmber,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = formatTimestamp(message.sentAt),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 11.sp),
                color = StarMuted,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(7.dp))
        if (file != null) {
            Column {
                Text(
                    text = "FILE",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 11.sp),
                    color = StarOrange,
                )
                Spacer(Modifier.height(3.dp))
                SelectionContainer {
                    Text(
                        text = file.name,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = StarText,
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "${formatFileSize(file.size)} · ${file.mime}",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = StarMuted,
                )
            }
        } else {
            SelectionContainer {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = StarText,
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = meta,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.5.sp, lineHeight = 11.sp),
            color = StarMuted,
        )
    }
}

private fun formatFileSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}

@Composable
private fun MessageComposer(
    enabled: Boolean,
    fileEnabled: Boolean,
    onSend: (String) -> Unit,
    onPickFile: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf("") }
    val canSend = enabled && text.isNotBlank()
    val send = {
        if (canSend) {
            onSend(text)
            text = ""
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF090706))
            .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(StarLine),
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            OutlinedTextField(
                value = text,
                onValueChange = { value ->
                    if (value.length <= Protocol.MAX_MESSAGE_CHARS) text = value
                },
                modifier = Modifier.weight(1f),
                enabled = enabled,
                placeholder = {
                    Text(
                        text = if (enabled) "TYPE A MESSAGE..." else "OPEN A ROOM TO START",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            lineHeight = 12.sp,
                        ),
                        color = StarMuted.copy(alpha = 0.75f),
                    )
                },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = StarText),
                shape = RoundedCornerShape(2.dp),
                maxLines = 4,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    autoCorrectEnabled = true,
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Send,
                ),
                keyboardActions = KeyboardActions(onSend = { send() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = StarOrange,
                    unfocusedBorderColor = StarLine,
                    disabledBorderColor = StarLine.copy(alpha = 0.6f),
                    cursorColor = StarOrange,
                    focusedContainerColor = Color(0xFF0C0907),
                    unfocusedContainerColor = Color(0xFF0C0907),
                    disabledContainerColor = Color(0xFF0C0907),
                    focusedTextColor = StarText,
                    unfocusedTextColor = StarText,
                    disabledTextColor = StarMuted,
                ),
            )
            Spacer(Modifier.width(6.dp))
            val sendShape = RoundedCornerShape(2.dp)
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(sendShape)
                    .background(Color(0xFF15100C))
                    .border(1.dp, if (fileEnabled) StarOrange.copy(alpha = 0.7f) else StarLine, sendShape)
                    .clickable(enabled = fileEnabled, role = Role.Button, onClick = onPickFile),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "FILE",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 12.sp),
                    color = if (fileEnabled) StarAmber else StarMuted,
                )
            }
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(sendShape)
                    .background(if (canSend) StarOrange else Color(0xFF15100C))
                    .border(1.dp, if (canSend) StarOrange else StarLine, sendShape)
                    .clickable(enabled = canSend, role = Role.Button, onClick = send),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "SEND",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 12.sp),
                    color = if (canSend) Color(0xFF1A0C00) else StarMuted,
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = "LAN ONLY · MESSAGES + HISTORY ENCRYPTED · CHECK IDENTITY CODES",
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 7.sp,
                lineHeight = 10.sp,
                letterSpacing = 0.2.sp,
            ),
            color = StarMuted,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

@Composable
private fun StarButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    filled: Boolean = true,
) {
    val shape = RoundedCornerShape(2.dp)
    val background = when {
        !enabled -> Color(0xFF15100C)
        filled -> StarOrange
        else -> Color.Transparent
    }
    val foreground = when {
        !enabled -> StarMuted
        filled -> Color(0xFF1A0C00)
        else -> StarOrange
    }
    val borderColor = if (enabled) StarOrange else StarLine

    Box(
        modifier = modifier
            .clip(shape)
            .background(background)
            .border(1.dp, borderColor, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = 46.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = foreground,
            maxLines = 1,
        )
    }
}

@Composable
private fun NoticeText(text: String, color: Color) {
    val shape = RoundedCornerShape(2.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(color.copy(alpha = 0.08f))
            .border(1.dp, color.copy(alpha = 0.5f), shape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = color,
        )
    }
}

@Composable
private fun AppFooter() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "STAR COMMUNICATIONS · ANDROID v${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 12.sp),
            color = StarMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "CREATED BY ISMAEEL M · NO ACCOUNTS · NO CLOUD",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.sp, lineHeight = 11.sp),
            color = StarMuted.copy(alpha = 0.8f),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ScanlineOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val step = 4.dp.toPx()
        val stroke = 1.dp.toPx()
        var y = 0f
        while (y < size.height) {
            drawLine(
                color = Color.Black.copy(alpha = 0.12f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = stroke,
            )
            y += step
        }
    }
}

private fun qrScanOptions(): ScanOptions =
    ScanOptions()
        .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
        .setPrompt("SCAN A STAR ROOM QR CODE")
        .setBeepEnabled(false)
        .setOrientationLocked(true)
        .setBarcodeImageEnabled(false)

private fun encodeQrMatrix(payload: String): BitMatrix? =
    runCatching {
        val hints = mapOf(
            EncodeHintType.MARGIN to 1,
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
        )
        QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 0, 0, hints)
    }.getOrNull()

@Composable
private fun RoomQrDialog(roomCode: String, payload: String, notice: String?, onDismiss: () -> Unit) {
    val matrix = remember(payload) { encodeQrMatrix(payload) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StarPanel,
        shape = RoundedCornerShape(4.dp),
        title = {
            Text(
                text = "ROOM QR CODE",
                style = MaterialTheme.typography.titleMedium,
                color = StarOrange,
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(216.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White)
                        .border(2.dp, StarOrange, RoundedCornerShape(2.dp))
                        .padding(8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (matrix != null) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val count = matrix.width
                            if (count <= 0 || matrix.height != count) return@Canvas
                            val module = minOf(size.width, size.height) / count
                            val left = (size.width - module * count) / 2f
                            val top = (size.height - module * count) / 2f
                            drawRect(color = Color.White, topLeft = Offset.Zero, size = size)
                            for (y in 0 until count) {
                                for (x in 0 until count) {
                                    if (matrix.get(x, y)) {
                                        drawRect(
                                            color = Color.Black,
                                            topLeft = Offset(left + x * module, top + y * module),
                                            size = Size(module + 0.5f, module + 0.5f),
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "COULD NOT MAKE QR CODE",
                            style = MaterialTheme.typography.labelSmall,
                            color = StarBlack,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "ROOM KEY",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 11.sp),
                    color = StarMuted,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = roomCode,
                    style = MaterialTheme.typography.titleMedium,
                    color = StarText,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = notice
                        ?: "On the second phone, open STAR, tap SCAN QR, and scan this code. Both phones must use the same Wi-Fi or hotspot. Allow nearby devices if asked.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (notice != null && notice.startsWith("Could not")) StarAmber else StarMuted,
                    textAlign = TextAlign.Center,
                )
            }
        },
        confirmButton = {
            StarButton(text = "DONE", onClick = onDismiss)
        },
    )
}

@Composable
private fun ClearHistoryDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StarPanel,
        shape = RoundedCornerShape(4.dp),
        title = {
            Text(
                text = "CLEAR LOCAL HISTORY?",
                style = MaterialTheme.typography.titleMedium,
                color = StarOrange,
            )
        },
        text = {
            Text(
                text = "This deletes the saved messages for this room on this device. Linked devices keep their own copies. This cannot be undone.",
                style = MaterialTheme.typography.bodyMedium,
                color = StarText,
            )
        },
        confirmButton = {
            StarButton(text = "CLEAR", onClick = onConfirm)
        },
        dismissButton = {
            StarButton(text = "CANCEL", onClick = onDismiss, filled = false)
        },
    )
}
