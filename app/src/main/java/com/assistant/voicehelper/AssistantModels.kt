package com.assistant.voicehelper.model

data class ScreenElement(
    val text: String?,
    val contentDescription: String?,
    val viewId: String?,
    val isClickable: Boolean,
    val isEditable: Boolean
)

sealed class AssistantState {
    object Idle : AssistantState()
    object Listening : AssistantState()
    data class Processing(val command: String) : AssistantState()
    data class Speaking(val message: String) : AssistantState()
    data class Error(val reason: String) : AssistantState()
}
