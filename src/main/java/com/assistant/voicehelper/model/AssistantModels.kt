package com.assistant.voicehelper.model

data class ScreenElement(
    val text: String,
    val contentDescription: String,
    val className: String,
    val viewId: String,
    val isClickable: Boolean,
    val boundsLabel: String
)

sealed class AssistantAction {
    data object ReadScreen : AssistantAction()
    data object NavigateBack : AssistantAction()
    data object NavigateHome : AssistantAction()
    data object OpenRecents : AssistantAction()
    data class ClickTarget(val targetQuery: String) : AssistantAction()
    data class Unknown(val rawText: String) : AssistantAction()
}
