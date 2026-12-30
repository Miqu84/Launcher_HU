package de.miqu.launcher

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.view.Window
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Lineares Layout mit Höchsthöhe, damit Dialoge auf kleinen Displays nicht überlaufen. */
class CappedLinearLayout(ctx: android.content.Context, private val maxH: Int) : LinearLayout(ctx) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val mode = View.MeasureSpec.getMode(heightMeasureSpec)
        val size = View.MeasureSpec.getSize(heightMeasureSpec)
        val h = if (mode == View.MeasureSpec.EXACTLY) {
            heightMeasureSpec
        } else {
            View.MeasureSpec.makeMeasureSpec(minOf(if (size == 0) maxH else size, maxH), View.MeasureSpec.AT_MOST)
        }
        super.onMeasure(widthMeasureSpec, h)
    }
}

class MenuItemDef(val text: String, val accent: Boolean = false, val action: () -> Unit)

fun pressableBg(activity: Activity, normal: Int, pressed: Int): StateListDrawable {
    val r = activity.dp(20).toFloat()
    return StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_pressed), roundedBg(pressed, r))
        addState(intArrayOf(), roundedBg(normal, r))
    }
}

fun bigButton(activity: Activity, text: String, accent: Boolean = false, onClick: () -> Unit): TextView {
    val tv = activity.label(text, 22f, if (accent) Colors.ON_ACCENT else Colors.TEXT, bold = accent)
    tv.gravity = Gravity.CENTER_VERTICAL
    tv.setPadding(activity.dp(24), 0, activity.dp(24), 0)
    tv.background = if (accent) {
        pressableBg(activity, Colors.TEAL, 0xFF7FF2DF.toInt())
    } else {
        pressableBg(activity, Colors.CARD, Colors.CARD_PRESSED)
    }
    tv.isClickable = true
    tv.setOnClickListener { onClick() }
    return tv
}

/** Offene Auswahlfenster, damit die Home-Taste sie mit den Einstellungen schließen kann. */
object OpenDialogs {
    private val list = ArrayList<java.lang.ref.WeakReference<Dialog>>()

    fun add(d: Dialog) {
        list.removeAll { it.get()?.isShowing != true }
        list.add(java.lang.ref.WeakReference(d))
    }

    fun closeAll() {
        list.asReversed().forEach { ref ->
            try {
                ref.get()?.takeIf { it.isShowing }?.dismiss()
            } catch (e: Exception) {
                // Fenster ist schon weg
            }
        }
        list.clear()
    }
}

/** Dunkler, abgerundeter Dialog mit grosser Ueberschrift und optionalem Schliessen-Button. */
fun styledDialog(
    activity: Activity,
    title: String,
    content: View,
    widthDp: Int = 640,
    showClose: Boolean = true
): Dialog {
    val dialog = Dialog(activity)
    dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

    val root = CappedLinearLayout(activity, (activity.resources.displayMetrics.heightPixels * 0.92f).toInt())
    root.orientation = LinearLayout.VERTICAL
    root.background = roundedBg(Colors.DOCK, activity.dp(28).toFloat())
    root.setPadding(activity.dp(24), activity.dp(20), activity.dp(24), activity.dp(20))

    val titleView = activity.label(title, 28f, bold = true)
    titleView.setPadding(activity.dp(8), 0, 0, activity.dp(16))
    root.addView(titleView)
    root.addView(content, LinearLayout.LayoutParams(MATCH, 0, 1f))
    if (showClose) {
        val close = bigButton(activity, "Schließen") { dialog.dismiss() }
        close.gravity = Gravity.CENTER
        // Schließen-Taste mittig und nicht über die ganze Breite
        root.addView(close, LinearLayout.LayoutParams(activity.dp(280), activity.dp(64)).apply {
            topMargin = activity.dp(16)
            gravity = Gravity.CENTER_HORIZONTAL
        })
    }

    dialog.setContentView(root)
    dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
    dialog.show()
    OpenDialogs.add(dialog)
    dialog.window?.setLayout(activity.dialogWidth(widthDp), WRAP)
    return dialog
}

/** Liste aus grossen Buttons. Ein Tipp schliesst den Dialog und fuehrt die Aktion aus. */
fun showBigMenu(
    activity: Activity,
    title: String,
    items: List<MenuItemDef>,
    message: String? = null,
    showClose: Boolean = true
): Dialog {
    var dialog: Dialog? = null
    val list = LinearLayout(activity)
    list.orientation = LinearLayout.VERTICAL

    if (message != null) {
        val msg = activity.label(message, 18f, Colors.WHITE_70)
        msg.setPadding(activity.dp(8), 0, activity.dp(8), activity.dp(16))
        list.addView(msg)
    }
    for (def in items) {
        val button = bigButton(activity, def.text, def.accent) {
            dialog?.dismiss()
            def.action()
        }
        list.addView(button, LinearLayout.LayoutParams(MATCH, activity.dp(72)).apply {
            bottomMargin = activity.dp(10)
        })
    }

    val scroll = ScrollView(activity)
    scroll.addView(list)
    val created = styledDialog(activity, title, scroll, 640, showClose)
    dialog = created
    return created
}

fun showMessage(activity: Activity, title: String, text: String) {
    showBigMenu(
        activity, title,
        listOf(MenuItemDef("OK", accent = true) {}),
        message = text,
        showClose = false
    )
}
