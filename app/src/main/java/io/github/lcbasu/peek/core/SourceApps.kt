package io.github.lcbasu.peek.core

/** Friendly names for the apps people check tokens from, for "from Telegram · 14:22". */
object SourceApps {
    private val LABELS =
        mapOf(
            "org.telegram.messenger" to "Telegram",
            "org.telegram.messenger.web" to "Telegram",
            "org.thunderdog.challegram" to "Telegram X",
            "com.twitter.android" to "X",
            "com.discord" to "Discord",
            "com.whatsapp" to "WhatsApp",
            "com.android.chrome" to "Chrome",
            "org.mozilla.firefox" to "Firefox",
            "com.brave.browser" to "Brave",
            "com.reddit.frontpage" to "Reddit",
            "org.thoughtcrime.securesms" to "Signal",
            "com.google.android.apps.messaging" to "Messages",
            "app.phantom" to "Phantom",
            "com.solflare.mobile" to "Solflare",
        )

    /** The app's name, or null for unknown packages (and for Peek itself). */
    fun label(packageName: String?): String? = packageName?.let { LABELS[it] }
}
