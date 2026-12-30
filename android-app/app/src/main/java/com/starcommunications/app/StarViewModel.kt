package com.starcommunications.app

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.IBinder
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Thin bridge between the screen and [RoomService].
 *
 * The ViewModel does not own the room. It binds to the service and forwards
 * actions to the service's [RoomSession]. The screen reads the session state
 * through [uiState].
 */
class StarViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application
    private val _uiState = MutableStateFlow(StarUiState())
    val uiState: StateFlow<StarUiState> = _uiState.asStateFlow()

    private var session: RoomSession? = null
    private var stateJob: kotlinx.coroutines.Job? = null
    private var bound = false

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as? RoomService.LocalBinder ?: return
            val connected = binder.session
            session = connected
            stateJob?.cancel()
            stateJob = viewModelScope.launch {
                connected.uiState.collect { state -> _uiState.value = state }
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            session = null
        }
    }

    init {
        bound = runCatching {
            app.bindService(
                Intent(app, RoomService::class.java),
                connection,
                Context.BIND_AUTO_CREATE,
            )
        }.getOrDefault(false)
    }

    fun onDisplayNameChange(value: String) = session?.onDisplayNameChange(value)

    fun onRoomCodeChange(value: String) = session?.onRoomCodeChange(value)

    fun onLocalNetworkPermissionDenied() = session?.onLocalNetworkPermissionDenied()

    fun openRoom() {
        session?.openRoom()
    }

    fun stageScannedRoom(raw: String): Boolean = session?.stageScannedRoom(raw) ?: false

    fun joinRoomFromQr(raw: String) {
        session?.joinRoomFromQr(raw)
    }

    fun prepareQrShare() {
        session?.prepareQrShare()
    }

    fun dismissQrShare() {
        session?.dismissQrShare()
    }

    fun closeRoom() {
        session?.closeRoom()
    }

    fun sendMessage(raw: String) {
        session?.sendMessage(raw)
    }

    fun setPeerVerified(deviceId: String, verified: Boolean) {
        session?.setPeerVerified(deviceId, verified)
    }

    fun clearHistory() {
        session?.clearHistory()
    }

    fun sendFile(uri: Uri) {
        session?.sendFile(uri)
    }

    override fun onCleared() {
        stateJob?.cancel()
        // Unbind only. If a room is open, the started foreground service and
        // its session keep running in the background.
        if (bound) {
            runCatching { app.unbindService(connection) }
            bound = false
        }
        super.onCleared()
    }
}
