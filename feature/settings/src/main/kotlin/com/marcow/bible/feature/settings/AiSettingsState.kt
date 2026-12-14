package com.marcow.bible.feature.settings

/** The AI-owned state the settings page displays, kept here so the screen remains a pure function. */
data class AiSettingsState(
    val signedIn: Boolean,
    val authError: String?,
    val modelId: String,
    val hasConversation: Boolean,
)
