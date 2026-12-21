package com.akhilesh.vdownloader

import android.content.Context
import android.webkit.CookieManager
import java.io.File

/**
 * Turns the cookies from the in-app sign-in screen into a cookies.txt file for yt-dlp,
 * so Instagram treats downloads as coming from your signed-in account.
 * The file stays in the app's private storage.
 */
object CookieStore {

    private val DOMAINS = listOf("instagram.com")

    fun file(ctx: Context) = File(ctx.filesDir, "cookies.txt")

    fun has(ctx: Context) = file(ctx).let { it.exists() && it.length() > 40 }

    fun isLoggedIn(): Boolean =
        CookieManager.getInstance().getCookie("https://www.instagram.com")?.contains("sessionid=") == true

    /** Returns how many cookies were written. */
    fun export(ctx: Context): Int {
        val cm = CookieManager.getInstance()
        cm.flush()
        val expiry = System.currentTimeMillis() / 1000 + 365L * 24 * 3600
        val sb = StringBuilder("# Netscape HTTP Cookie File\n")
        var count = 0
        for (d in DOMAINS) {
            val raw = cm.getCookie("https://www.$d") ?: continue
            raw.split(";").map { it.trim() }.filter { "=" in it }.forEach { kv ->
                val parts = kv.split("=", limit = 2)
                sb.append(".$d\tTRUE\t/\tTRUE\t$expiry\t${parts[0]}\t${parts[1]}\n")
                count++
            }
        }
        if (count > 0) file(ctx).writeText(sb.toString())
        return count
    }

    fun clear(ctx: Context) {
        file(ctx).delete()
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
    }
}
