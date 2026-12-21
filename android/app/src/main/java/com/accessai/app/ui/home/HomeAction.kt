package com.accessai.app.ui.home

import androidx.annotation.StringRes
import com.accessai.app.R

/**
 * Represents all user actions available from the AccessAI Home Screen.
 * Each action maps to its planned implementation phase so Phase 1 stays transparent
 * with zero silent or misleading placeholder controls.
 */
enum class HomeAction(
    @param:StringRes val statusMessageRes: Int,
) {
    DESCRIBE_SURROUNDINGS(R.string.status_describe_pending),
    READ_TEXT(R.string.status_read_text_pending),
    IDENTIFY_OBJECTS(R.string.status_objects_pending),
    ASK_QUESTION(R.string.status_question_pending),
    HISTORY(R.string.status_history_pending),
    SETTINGS(R.string.status_settings_pending),
    HELP(R.string.status_help_preview),
    VOICE_COMMAND(R.string.status_voice_pending),
}
