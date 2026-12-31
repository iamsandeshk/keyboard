package com.sandesh.glowkeys.ime

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.sandesh.glowkeys.core.FieldPolicy
import com.sandesh.glowkeys.render.Board
import com.sandesh.glowkeys.render.FieldKind
import com.sandesh.glowkeys.render.KeyIcon

/** How the keyboard should behave in one text field. */
class Field(val policy: FieldPolicy, val board: Board, val kind: FieldKind, val enter: KeyIcon, val action: Int?, val raw: Boolean) {
    companion object {
        fun of(info: EditorInfo): Field {
            val type = info.inputType
            val base = type and InputType.TYPE_MASK_CLASS
            val variation = type and InputType.TYPE_MASK_VARIATION
            val text = base == InputType.TYPE_CLASS_TEXT
            val password = text && variation in setOf(
                InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            ) || base == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            val kind = when {
                text && variation in setOf(InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS) -> FieldKind.EMAIL
                text && variation == InputType.TYPE_TEXT_VARIATION_URI -> FieldKind.URL
                else -> FieldKind.TEXT
            }
            val names = text && variation in setOf(InputType.TYPE_TEXT_VARIATION_PERSON_NAME, InputType.TYPE_TEXT_VARIATION_FILTER)
            val words = text && !password && kind == FieldKind.TEXT && type and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS == 0
            val policy = FieldPolicy(
                isPrivate = password || info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0,
                composes = words,
                corrects = words && !names,
                capitalises = text && !password && kind == FieldKind.TEXT,
            )
            val action = (info.imeOptions and EditorInfo.IME_MASK_ACTION).takeIf {
                info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION == 0 && it != EditorInfo.IME_ACTION_NONE && it != EditorInfo.IME_ACTION_UNSPECIFIED
            }
            val board = when (base) {
                InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_DATETIME -> Board.NUMBERS
                InputType.TYPE_CLASS_PHONE -> Board.PHONE
                else -> Board.LETTERS
            }
            val enter = when (action) {
                EditorInfo.IME_ACTION_SEARCH -> KeyIcon.SEARCH
                EditorInfo.IME_ACTION_SEND -> KeyIcon.SEND
                EditorInfo.IME_ACTION_DONE -> KeyIcon.DONE
                EditorInfo.IME_ACTION_NEXT, EditorInfo.IME_ACTION_GO -> KeyIcon.NEXT
                else -> KeyIcon.ENTER
            }
            return Field(policy, board, kind, enter, action, type == InputType.TYPE_NULL)
        }
    }
}
