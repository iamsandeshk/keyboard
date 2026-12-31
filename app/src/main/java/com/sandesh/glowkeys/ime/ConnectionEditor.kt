package com.sandesh.glowkeys.ime

import android.inputmethodservice.InputMethodService
import android.view.KeyEvent
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import com.sandesh.glowkeys.core.Editor

/** Edits the app's own text field. */
class ConnectionEditor(private val service: InputMethodService) : Editor {
    var selectionStart = 0
    var selectionEnd = 0
    var raw = false
    private val ic: InputConnection? get() = service.currentInputConnection

    override fun before(count: Int) = ic?.getTextBeforeCursor(count, 0)?.toString().orEmpty()
    override fun after(count: Int) = ic?.getTextAfterCursor(count, 0)?.toString().orEmpty()
    override fun hasSelection() = selectionStart != selectionEnd
    override fun compose(text: String) { ic?.setComposingText(text, 1) }
    override fun recompose(count: Int): Boolean {
        val c = ic ?: return false
        val t = c.getExtractedText(ExtractedTextRequest(), 0) ?: return false
        val end = t.startOffset + t.selectionEnd
        return end >= count && t.selectionStart == t.selectionEnd && c.setComposingRegion(end - count, end)
    }
    override fun finishComposing() { ic?.finishComposingText() }
    override fun commit(text: String) { ic?.commitText(text, 1) }
    override fun delete(count: Int) {
        val c = ic ?: return
        if (raw || c.getTextBeforeCursor(1, 0).isNullOrEmpty()) service.sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        else c.deleteSurroundingText(count, 0)
    }
    override fun deleteSelection() {
        ic?.commitText("", 1)
        selectionEnd = selectionStart
    }
    override fun capsNeeded(): Boolean {
        val type = service.currentInputEditorInfo?.inputType ?: return false
        return type != 0 && (ic?.getCursorCapsMode(type) ?: 0) != 0
    }
    override fun moveCursor(by: Int) = repeat(kotlin.math.abs(by)) {
        service.sendDownUpKeyEvents(if (by < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT)
    }
    override fun batch(block: () -> Unit) {
        val c = ic ?: return
        c.beginBatchEdit()
        try { block() } finally { c.endBatchEdit() }
    }
}
