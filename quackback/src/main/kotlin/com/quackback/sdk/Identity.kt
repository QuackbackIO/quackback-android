package com.quackback.sdk

/**
 * Identity to pass to [Quackback.configure] so the widget can associate activity
 * with the current user at setup time.
 *
 * Equivalent to calling [Quackback.identify] with an ssoToken immediately after
 * configure. Omit the `identity` parameter for anonymous sessions: the widget
 * starts anonymous by default.
 */
sealed class Identity {
    /**
     * Identify the current user with a JWT signed by your backend with the
     * widget secret (HS256, with `sub`, `email` and `exp` claims).
     */
    data class SsoToken(val token: String) : Identity()
}
