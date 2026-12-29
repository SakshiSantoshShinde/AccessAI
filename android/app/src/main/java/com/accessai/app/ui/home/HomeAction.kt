package com.accessai.app.ui.home

import androidx.annotation.StringRes
import com.accessai.app.R

/**
 * Represents all user actions available from the AccessAI Home Screen.
 */
enum class HomeAction(
    @param:StringRes val statusMessageRes: Int,
) {
    DESCRIBE_SURROUNDINGS(R.string.status_describe_pending),
    READ_TEXT(R.string.status_read_text_pending),
    IDENTIFY_OBJECTS(R.string.status_objects_pending),
    ASK_QUESTION(R.string.status_question_pending),
    SMART_AGENT(R.string.status_smart_agent_pending),
    IDENTIFY_CURRENCY(R.string.status_currency_pending),
    CALL_CAREGIVER(R.string.status_call_caregiver),
    HISTORY(R.string.status_history_pending),
    SETTINGS(R.string.status_settings_pending),
    HELP(R.string.status_help_preview),
    VOICE_COMMAND(R.string.status_voice_pending),
}
