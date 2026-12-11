package ph.kanta.reborn.ui

import java.net.URI
import java.net.URISyntaxException
import java.util.Locale

class BrowserFilter {
    private val adBlockList =
        setOf(
            "doubleclick.net",
            "googleadservices.com",
            "googlesyndication.com",
            "adservice.google.com",
            "adnxs.com",
            "adsystem.com",
            "amazon-adsystem.com",
            "adform.net",
            "criteo.com",
            "taboola.com",
            "outbrain.com",
            "scorecardresearch.com",
            "quantserve.com",
            "appnexus.com",
            "rubiconproject.com",
            "openx.net",
            "adroll.com",
            "media.net",
            "adtech.com",
            "advertising.com",
        )

    fun shouldBlock(host: String?): Boolean {
        if (host == null) return false
        val normalized = host.lowercase(Locale.ROOT).removeSuffix(".")
        for (pattern in adBlockList) {
            if (normalized == pattern || normalized.endsWith(".$pattern")) {
                return true
            }
        }
        return false
    }

    // A syntactically invalid URI is an invalid URL by contract (Java behavior kept 1:1).
    @Suppress("SwallowedException")
    fun isValidUrl(url: String?): Boolean {
        if (url == null) return false
        return try {
            val uri = URI(url)
            val schemeOk =
                "http".equals(uri.scheme, ignoreCase = true) ||
                    "https".equals(uri.scheme, ignoreCase = true)
            schemeOk && uri.host != null && uri.rawUserInfo == null
        } catch (invalid: URISyntaxException) {
            false
        }
    }
}
