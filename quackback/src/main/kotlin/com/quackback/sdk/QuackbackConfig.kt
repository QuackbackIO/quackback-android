package com.quackback.sdk
import android.net.Uri

enum class QuackbackPosition { BOTTOM_RIGHT, BOTTOM_LEFT }

/**
 * SDK configuration. The widget's colors and light/dark mode come from the
 * instance's widget settings.
 */
data class QuackbackConfig(
    val instanceUrl: String,
    val placement: QuackbackPosition = QuackbackPosition.BOTTOM_RIGHT,
    val locale: String? = null,
) {
    val widgetURL: String get() = Uri.parse(instanceUrl).buildUpon()
        .path("/widget")
        .appendQueryParameter("source", "native")
        .appendQueryParameter("platform", "android")
        .apply { locale?.let { appendQueryParameter("locale", it) } }
        .build().toString()
}
