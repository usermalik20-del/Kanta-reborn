package ph.kanta.reborn.ui;

import java.util.*;

public final class BrowserFilter {
    private final Set<String> adBlockList = new HashSet<>();

    public BrowserFilter() {
        adBlockList.addAll(Arrays.asList(
            "doubleclick.net", "googleadservices.com", "googlesyndication.com",
            "adservice.google.com", "adnxs.com", "adsystem.com", "amazon-adsystem.com",
            "adform.net", "criteo.com", "taboola.com", "outbrain.com",
            "scorecardresearch.com", "quantserve.com", "appnexus.com", "rubiconproject.com",
            "openx.net", "adroll.com", "media.net", "adtech.com", "advertising.com"));
    }

    public boolean shouldBlock(String host) {
        if (host == null) return false;
        host = host.toLowerCase(Locale.ROOT);
        if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        for (String pattern : adBlockList) {
            if (host.equals(pattern) || host.endsWith("." + pattern)) {
                return true;
            }
        }
        return false;
    }

    public boolean isValidUrl(String url) {
        if (url == null) return false;
        try {
            java.net.URI uri = new java.net.URI(url);
            String scheme = uri.getScheme();
            return ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                    && uri.getHost() != null && uri.getRawUserInfo() == null;
        } catch (java.net.URISyntaxException invalid) {
            return false;
        }
    }
}
