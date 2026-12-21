package com.accessai.app.ui.camera

import androidx.annotation.StringRes
import com.accessai.app.R

/**
 * Defines which workflow opened [CameraActivity].
 * Phases 3-5 will route captured images to the matching backend endpoint or ML Kit OCR.
 */
enum class CameraMode(
    @param:StringRes val titleRes: Int,
) {
    DESCRIBE_SURROUNDINGS(R.string.action_describe_surroundings),
    READ_TEXT(R.string.action_read_text),
    IDENTIFY_OBJECTS(R.string.action_identify_objects),
    ASK_QUESTION(R.string.action_ask_question),
    ;

    companion object {
        const val EXTRA_MODE = "extra_camera_mode"

        fun fromName(name: String?): CameraMode {
            return entries.firstOrNull { it.name == name } ?: DESCRIBE_SURROUNDINGS
        }
    }
}
