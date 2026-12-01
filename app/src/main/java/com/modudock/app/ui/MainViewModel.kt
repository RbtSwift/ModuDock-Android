package com.modudock.app.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.modudock.app.ModuDockApp
import com.modudock.app.data.ModuDockRepository
import com.modudock.app.data.ModuleId
import com.modudock.app.data.Settings
import com.modudock.app.net.PairResult
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(private val repository: ModuDockRepository) : ViewModel() {
    val settings = repository.settings.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        Settings(),
    )

    val paired = repository.paired.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList(),
    )

    val history = repository.history.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList(),
    )

    val peers = repository.peers
    val connections = repository.connections
    val battery = repository.battery
    val remote = repository.remote
    val transfers = repository.transfers
    val smsThreads = repository.smsThreads
    val events = repository.events

    suspend fun pair(hosts: List<String>, port: Int, pin: String): PairResult =
        repository.pair(hosts, port, pin)

    suspend fun pairWithQr(raw: String): PairResult = repository.pairWithQr(raw)

    fun connect(id: String) = repository.connectDevice(id)

    fun disconnect(id: String) = repository.disconnectDevice(id)

    fun forget(id: String) = repository.forgetDevice(id)

    fun sendText(text: String): Boolean = repository.sendText(text)

    fun sendFiles(uris: List<Uri>) = repository.sendFiles(uris)

    fun sendFile(uri: Uri) = repository.sendFile(uri)

    fun refreshPeers() = repository.refresh()

    fun setTheme(theme: String) = viewModelScope.launch { repository.setTheme(theme) }

    fun toggleModule(id: ModuleId, enabled: Boolean) =
        viewModelScope.launch { repository.setModule(id, enabled) }

    fun resetModules() = viewModelScope.launch { repository.resetModules() }

    fun clearHistory() = viewModelScope.launch { repository.clearHistory() }

    fun setActive(id: String) = viewModelScope.launch { repository.setActiveDevice(id) }

    fun cycleDevice() = viewModelScope.launch { repository.cycleActiveDevice() }

    fun setClipboardSync(enabled: Boolean) =
        viewModelScope.launch { repository.setClipboardSync(enabled) }

    fun setAutoAcceptFiles(enabled: Boolean) =
        viewModelScope.launch { repository.setAutoAcceptFiles(enabled) }

    fun notify(text: String) = repository.notify(text)

    fun mediaCommand(action: String): Boolean = repository.mediaCommand(action)

    fun setVolume(percent: Int): Boolean = repository.setVolume(percent)

    fun mute(muted: Boolean): Boolean = repository.mute(muted)

    fun playLocate(): Boolean {
        repository.playLocate()
        return true
    }

    fun stopLocate(): Boolean {
        repository.stopLocate()
        return true
    }

    fun answerCall(): Boolean = repository.answerCall()

    fun rejectCall(): Boolean = repository.rejectCall()

    fun muteCall(): Boolean = repository.muteCall()

    fun requestSms(): Boolean = repository.requestSms()

    fun sendSms(to: String, text: String): Boolean = repository.sendSms(to, text)

    fun requestStorage(): Boolean = repository.requestStorage()

    fun stopStorage() = repository.stopStorage()

    fun startMirror(): Boolean = repository.startMirror()

    fun stopMirror(): Boolean = repository.stopMirror()

    fun requestMedia(): Boolean = repository.requestMedia()

    fun nameOf(id: String?): String = repository.nameOf(id)

    companion object {
        fun factory(app: ModuDockApp): ViewModelProvider.Factory = viewModelFactory {
            initializer { MainViewModel(app.repository) }
        }
    }
}
