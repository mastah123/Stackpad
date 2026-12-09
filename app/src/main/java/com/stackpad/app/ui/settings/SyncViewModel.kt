package com.stackpad.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.stackpad.app.AppContainer
import com.stackpad.app.data.db.PairedDeviceDao
import com.stackpad.app.data.db.PairedDeviceEntity
import com.stackpad.app.data.sync.SyncException
import com.stackpad.app.data.sync.SyncManager
import com.stackpad.app.data.sync.SyncOutcome
import com.stackpad.app.domain.sync.PairingPayload
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One-off results shown as a snackbar. */
sealed interface SyncMessage {
    data class Synced(val deviceName: String, val outcome: SyncOutcome) : SyncMessage
    data class Paired(val deviceName: String, val outcome: SyncOutcome) : SyncMessage
    data class Failed(val error: SyncException) : SyncMessage
    data object NotACode : SyncMessage
    data object ScanFailed : SyncMessage
}

class SyncViewModel(
    private val manager: SyncManager,
    devices: PairedDeviceDao,
) : ViewModel() {
    val paired: StateFlow<List<PairedDeviceEntity>> =
        devices.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _messages = MutableSharedFlow<SyncMessage>(extraBufferCapacity = 4)
    val messages: SharedFlow<SyncMessage> = _messages.asSharedFlow()

    fun onScanned(text: String?) {
        val payload = text?.let(PairingPayload::fromQrText)
        if (payload == null) {
            _messages.tryEmit(SyncMessage.NotACode)
            return
        }
        run { SyncMessage.Paired(payload.deviceName, manager.pair(payload)) }
    }

    fun onScanFailed() {
        _messages.tryEmit(SyncMessage.ScanFailed)
    }

    fun syncNow(device: PairedDeviceEntity) = run { SyncMessage.Synced(device.name, manager.syncNow(device)) }

    fun forget(device: PairedDeviceEntity) {
        viewModelScope.launch { manager.forget(device.deviceId) }
    }

    private fun run(block: suspend () -> SyncMessage) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            val message = try {
                block()
            } catch (e: SyncException) {
                SyncMessage.Failed(e)
            } catch (e: Exception) {
                SyncMessage.Failed(SyncException(SyncException.Kind.PROTOCOL, e.message ?: "", e))
            }
            _busy.value = false
            _messages.emit(message)
        }
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer { SyncViewModel(container.syncManager, container.pairedDeviceDao) }
        }
    }
}
