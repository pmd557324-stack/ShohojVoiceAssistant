package com.assistant.voicehelper.voice

import com.assistant.voicehelper.model.AssistantState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class VoiceAssistantManager {

    private val _state = MutableStateFlow<AssistantState>(AssistantState.Idle)
    val state: StateFlow<AssistantState> = _state.asStateFlow()

    fun startListening() {
        _state.value = AssistantState.Listening
    }

    fun processCommand(command: String) {
        _state.value = AssistantState.Processing(command)
    }

    fun speak(message: String) {
        _state.value = AssistantState.Speaking(message)
    }

    fun resetToIdle() {
        _state.value = AssistantState.Idle
    }

    fun reportError(reason: String) {
        _state.value = AssistantState.Error(reason)
    }
}
