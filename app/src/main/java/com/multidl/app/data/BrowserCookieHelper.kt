package com.multidl.app.data

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import java.io.File
import java.net.URI

object BrowserCookieHelper {

    fun getCookieHeaderForUrl(rawUrl: String): String? {
        return runCatching {
            val cm = CookieManager.getInstance()
            val direct = cm.getCookie(rawUrl)?.trim()
            if (!direct.isNullOrBlank()) return@runCatching direct

            val host = URI(rawUrl).host?.removePrefix("www.")?.removePrefix("m.") ?: return@runCatching null
            cm.getCookie("https://$host")?.trim()?.takeIf { it.isNotBlank() }
                ?: cm.getCookie("https://www.$host")?.trim()?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    /**
     * Exports WebView cookies for the target URL/domain into a Netscape cookies.txt file
     * compatible with yt-dlp --cookies.
     */
    fun exportNetscapeCookiesFile(context: Context, rawUrl: String): File? {
        return runCatching {
            val uri = URI(rawUrl)
            val host = uri.host?.lowercase() ?: return@runCatching null
            val baseDomain = extractBaseDomain(host)

            val candidateUrls = linkedSetOf(
                rawUrl,
                "https://$host",
                "https://www.$baseDomain",
                "https://m.$baseDomain",
                "https://$baseDomain"
            )

            val cm = CookieManager.getInstance()
            val cookieMap = linkedMapOf<String, String>()
            for (u in candidateUrls) {
                val raw = cm.getCookie(u) ?: continue
                raw.split(";").forEach { pair ->
                    val idx = pair.indexOf('=')
                    if (idx > 0) {
                        val k = pair.substring(0, idx).trim()
                        val v = pair.substring(idx + 1).trim()
                        if (k.isNotBlank() && !cookieMap.containsKey(k)) {
                            cookieMap[k] = v
                        }
                    }
                }
            }

            if (cookieMap.isEmpty()) return@runCatching null

            val file = File(context.cacheDir, "multidl_cookies_${baseDomain.hashCode()}.txt")
            val sb = StringBuilder("# Netscape HTTP Cookie File\n")
            val domainField = ".$baseDomain"
            for ((name, value) in cookieMap) {
                sb.append(domainField)
                    .append("\tTRUE\t/\tTRUE\t2147483647\t")
                    .append(name)
                    .append('\t')
                    .append(value)
                    .append('\n')
            }
            file.writeText(sb.toString(), Charsets.UTF_8)
            file
        }.getOrNull()
    }

    fun clearAllCookiesAndStorage() {
        runCatching {
            val cm = CookieManager.getInstance()
            cm.removeAllCookies(null)
            cm.flush()
        }
        runCatching {
            WebStorage.getInstance().deleteAllData()
        }
    }

    private fun extractBaseDomain(host: String): String {
        val clean = host.removePrefix("www.").removePrefix("m.").removePrefix("mobile.")
        val parts = clean.split(".")
        return if (parts.size >= 2) "${parts[parts.size - 2]}.${parts.last()}" else clean
    }
}
