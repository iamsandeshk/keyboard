package com.sandesh.glowkeys.ime

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.sandesh.glowkeys.app.MainActivity
import com.sandesh.glowkeys.core.Dictionary
import com.sandesh.glowkeys.core.Suggester
import com.sandesh.glowkeys.data.Hand
import com.sandesh.glowkeys.data.Stores
import com.sandesh.glowkeys.render.Board
import com.sandesh.glowkeys.render.BoardSpec
import com.sandesh.glowkeys.render.KeyCode
import java.util.concurrent.Executors

class GlowKeysService : InputMethodService(), Host, LifecycleOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry

    override val appEditor by lazy { ConnectionEditor(this) }
    private lateinit var stores: Stores
    private lateinit var controller: KeyboardController
    private lateinit var feedback: Feedback
    private val painters = PainterCache()
    private val worker = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var clipboard: ClipboardManager
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener { readClip() }

    override fun onCreate() {
        super.onCreate()
        saved.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
        stores = Stores.get(this)
        feedback = Feedback(this)
        controller = KeyboardController(this, stores)
        clipboard = getSystemService(ClipboardManager::class.java)
        clipboard.addPrimaryClipChangedListener(clipListener)
        worker.execute {
            val dictionary = Dictionary.read(assets.open("dict/en_words.txt").bufferedReader(), assets.open("dict/en_next.txt").bufferedReader())
            main { controller.suggester = Suggester(dictionary, stores.learned) }
        }
        warm()
    }

    /** Draws the boards ahead of the first showing, away from the main thread. */
    private fun warm() {
        val p = stores.settings.value
        val m = resources.displayMetrics
        if (p.hand != Hand.FULL) return
        Executors.newSingleThreadExecutor().run {
            execute {
                val spec = BoardSpec(Board.LETTERS, m.widthPixels, m.density, p.keyHeight, landscape(), p.numberRow)
                painters.get(spec, p.theme, p.accent, p.borders)
                painters.get(spec.copy(board = Board.SYMBOLS), p.theme, p.accent, p.borders)
            }
            shutdown()
        }
    }

    private fun landscape() = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    override fun onCreateInputView(): View {
        window.window?.decorView?.let {
            it.setViewTreeLifecycleOwner(this)
            it.setViewTreeSavedStateRegistryOwner(this)
        }
        return ComposeView(this).apply { setContent { KeyboardUi(controller, painters) } }
    }

    // A full-screen editor would hide the app in landscape.
    override fun onEvaluateFullscreenMode() = false

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
        appEditor.selectionStart = info.initialSelStart.coerceAtLeast(0)
        appEditor.selectionEnd = info.initialSelEnd.coerceAtLeast(0)
        val field = Field.of(info)
        appEditor.raw = field.raw
        controller.start(field, restarting)
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
        controller.keepNote()
        stores.learned.flush()
    }

    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        appEditor.selectionStart = newSelStart
        appEditor.selectionEnd = newSelEnd
        controller.cursorMoved()
    }

    override fun onDestroy() {
        clipboard.removePrimaryClipChangedListener(clipListener)
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        stores.learned.flush()
        worker.shutdown()
        super.onDestroy()
    }

    private fun readClip() {
        if (!stores.settings.value.clipboard || controller.isPrivate) return
        val clip = clipboard.primaryClip ?: return
        val sensitive = clip.description.extras?.getBoolean(SENSITIVE) == true
        if (clip.itemCount == 0 || !clip.description.hasMimeType("text/*")) return
        val text = clip.getItemAt(0).text?.toString() ?: return
        if (stores.clips.add(text, sensitive)) stores.clips.clips.find { it.text == text }?.let(controller::clipAdded)
    }

    override fun performEnter(field: Field) {
        val action = field.action
        if (action != null) currentInputConnection?.performEditorAction(action) else sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
    }

    override fun editMenu(id: Int) { currentInputConnection?.performContextMenuAction(id) }

    override fun key(code: Int, shift: Boolean) {
        val ic: InputConnection = currentInputConnection ?: return
        val t = SystemClock.uptimeMillis()
        val meta = if (shift) KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON else 0
        // Fields only extend the selection if they see Shift itself go down first.
        if (shift) ic.sendKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SHIFT_LEFT, 0, meta))
        ic.sendKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0, meta))
        ic.sendKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0, meta))
        if (shift) ic.sendKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_SHIFT_LEFT, 0, 0))
    }

    override fun openApp(screen: String) {
        requestHideSelf(0)
        startActivity(Intent(this, MainActivity::class.java).putExtra(MainActivity.SCREEN, screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
    }

    override fun hide() = requestHideSelf(0)
    override fun background(task: () -> Unit) { if (!worker.isShutdown) worker.execute(task) }
    override fun main(task: () -> Unit) { handler.post(task) }
    override fun now() = System.currentTimeMillis()
    override fun feedback(code: KeyCode?) = stores.settings.value.let { feedback.press(it.haptics, it.sound, code) }

    private companion object {
        /** [ClipDescription.EXTRA_IS_SENSITIVE], which apps may set on any Android version. */
        const val SENSITIVE = "android.content.extra.IS_SENSITIVE"
    }
}
