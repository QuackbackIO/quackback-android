package com.quackback.sdk.internal
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.app.Dialog
import android.os.Bundle
import android.view.*
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import androidx.fragment.app.DialogFragment
import com.quackback.sdk.Quackback

/**
 * The panel. It has a no-argument constructor so the system can recreate it
 * (on rotation, for example); it finds the WebView through [Quackback].
 */
internal class PanelBottomSheet : DialogFragment() {
    private val wvManager: QuackbackWebViewManager? get() = Quackback.webViewManager()
    private var webViewHolder: FrameLayout? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NO_FRAME, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        // Recreated after the SDK was torn down (or the process died): nothing to show.
        if (wvManager == null) { dismissAllowingStateLoss(); return }
        Quackback.panelCreated(this)
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        return super.onCreateDialog(savedInstanceState).apply {
            window?.apply {
                setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                // Disable default window animation — we animate the content view instead
                setWindowAnimations(0)
            }
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        val wvManager = wvManager
        wvManager?.attachTo(requireActivity())
        wvManager?.loadIfNeeded()
        val layout = FrameLayout(requireContext()).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        webViewHolder = layout
        wvManager?.webView?.let {
            (it.parent as? ViewGroup)?.removeView(it)
            layout.addView(it, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        return layout
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // Slide up from bottom + fade in
        val screenHeight = resources.displayMetrics.heightPixels.toFloat()
        view.translationY = screenHeight * 0.15f
        view.alpha = 0f
        AnimatorSet().apply {
            playTogether(
                ObjectAnimator.ofFloat(view, View.TRANSLATION_Y, 0f),
                ObjectAnimator.ofFloat(view, View.ALPHA, 1f)
            )
            duration = 300
            interpolator = DecelerateInterpolator(1.5f)
            start()
        }
    }

    override fun dismiss() {
        val v = view ?: run { super.dismiss(); return }
        // Slide down + fade out, then actually dismiss
        AnimatorSet().apply {
            playTogether(
                ObjectAnimator.ofFloat(v, View.TRANSLATION_Y, resources.displayMetrics.heightPixels * 0.15f),
                ObjectAnimator.ofFloat(v, View.ALPHA, 0f)
            )
            duration = 200
            interpolator = DecelerateInterpolator()
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    super@PanelBottomSheet.dismiss()
                }
            })
            start()
        }
    }

    override fun onDestroyView() {
        // A newer panel may already hold the WebView (close then open): only
        // let go of it while it is still in this panel.
        val wv = wvManager?.webView
        if (wv != null && wv.parent === webViewHolder) {
            webViewHolder?.removeView(wv)
            wvManager?.attachTo(null)
        }
        webViewHolder = null
        super.onDestroyView()
    }

    override fun onDestroy() {
        super.onDestroy()
        // A configuration change recreates the panel; only a real dismissal closes it.
        if (activity?.isChangingConfigurations != true) Quackback.panelClosed(this)
    }
}
