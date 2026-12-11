package de.miqu.launcher

import android.inputmethodservice.InputMethodService
import android.view.View

/**
 * Leere Tastatur ohne Tasten. Sie steht nur in der Tastaturliste und muss nicht aktiviert werden.
 * Manche Geräte halten Apps mit einer Tastatur eher am Leben, dadurch bleibt die Bedienungshilfe an.
 */
class EmptyKeyboardService : InputMethodService() {
    override fun onCreateInputView(): View = View(this)
}
