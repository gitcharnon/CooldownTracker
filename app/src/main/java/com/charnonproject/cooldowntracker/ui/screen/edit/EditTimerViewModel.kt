package com.charnonproject.cooldowntracker.ui.screen.edit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.charnonproject.cooldowntracker.domain.model.CooldownTimerModel
import com.charnonproject.cooldowntracker.domain.model.TimerPresetModel
import com.charnonproject.cooldowntracker.domain.model.TimerStatus
import com.charnonproject.cooldowntracker.domain.repository.TimerRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Project: CooldownTracker
 * File: EditTimerViewModel
 * * Description: [...]
 * * Created by lakec on 11/19/2026 at 3:17 AM
 * * Update Logs:
 */


class EditTimerViewModel(
    private val repository: TimerRepository
) : ViewModel() {

    private val _state = MutableStateFlow(EditTimerContract.State())
    val state: StateFlow<EditTimerContract.State> = _state.asStateFlow()

    private val _effect = Channel<EditTimerContract.Effect>(Channel.BUFFERED)
    val effect = _effect.receiveAsFlow()

    fun onIntent(intent: EditTimerContract.Intent) {
        when (intent) {
            is EditTimerContract.Intent.ChangeTitle -> {
                _state.update { it.copy(title = intent.text, titleError = null) }
            }
            is EditTimerContract.Intent.ChangeHours -> {
                _state.update { it.copy(hours = intent.value.filter(Char::isDigit).take(2)) }
            }
            is EditTimerContract.Intent.ChangeMinutes -> {
                _state.update { it.copy(minutes = intent.value.filter(Char::isDigit).take(2)) }
            }
            is EditTimerContract.Intent.ChangeSeconds -> {
                _state.update { it.copy(seconds = intent.value.filter(Char::isDigit).take(2)) }
            }
            EditTimerContract.Intent.ToggleAutoRepeat -> {
                _state.update { it.copy(isAutoRepeat = !it.isAutoRepeat) }
            }
            EditTimerContract.Intent.ToggleSaveAsPreset -> {
                _state.update { it.copy(saveAsPreset = !it.saveAsPreset) }
            }
            is EditTimerContract.Intent.SubmitSave -> saveTimer(intent.groupId)
        }
    }

    private fun saveTimer(groupId: Long) {
        val current = _state.value
        if (current.title.isBlank()) {
            _state.update { it.copy(titleError = "กรุณาตั้งชื่อรายการ") }
            return
        }

        val h = current.hours.toLongOrNull() ?: 0L
        val m = current.minutes.toLongOrNull() ?: 0L
        val s = current.seconds.toLongOrNull() ?: 0L
        val totalMillis = ((h * 3600) + (m * 60) + s) * 1000L

        if (totalMillis <= 0L) {
            _state.update { it.copy(titleError = "เวลารวมต้องมากกว่า 0 วินาที") }
            return
        }

        viewModelScope.launch {
            if (current.saveAsPreset) {
                repository.insertPreset(
                    TimerPresetModel(
                        groupId = groupId,
                        title = current.title.trim(),
                        defaultDurationMillis = totalMillis,
                        isAutoRepeat = current.isAutoRepeat
                    )
                )
            }

            repository.insertTimer(
                CooldownTimerModel(
                    groupId = groupId,
                    title = current.title.trim(),
                    status = TimerStatus.IDLE,
                    totalDurationMillis = totalMillis,
                    remainingMillis = totalMillis,
                    isAutoRepeat = current.isAutoRepeat
                )
            )

            // รีเซ็ตฟอร์มและสั่งปิด BottomSheet
            _state.value = EditTimerContract.State()
            _effect.send(EditTimerContract.Effect.DismissSheet)
        }
    }
}