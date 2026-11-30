package com.typeloop.app

import android.text.InputType
import android.view.inputmethod.EditorInfo

/** Allows ordinary text editors and rejects password or app-marked sensitive fields. */
internal object EditorFieldPolicy {
    fun isSupported(inputType: Int, imeOptions: Int): Boolean {
        if ((inputType and InputType.TYPE_MASK_CLASS) != InputType.TYPE_CLASS_TEXT) return false

        val variation = inputType and InputType.TYPE_MASK_VARIATION
        if (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
        ) return false

        if ((imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0) return false
        return true
    }
}
