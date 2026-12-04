package ph.kanta.reborn.ui;

public class BrowserFilterTest {
    public static void main(String[] args) {
        BrowserFilter filter = new BrowserFilter();
        int passed = 0, failed = 0;

        // Test adblock exact match
        if (filter.shouldBlock("doubleclick.net")) passed++; else failed++;
        
        // Test adblock dot-suffix match
        if (filter.shouldBlock("cdn.doubleclick.net")) passed++; else failed++;
        if (filter.shouldBlock("ad.googleadservices.com")) passed++; else failed++;
        
        // Test no match
        if (!filter.shouldBlock("google.com")) passed++; else failed++;
        if (!filter.shouldBlock("youtube.com")) passed++; else failed++;
        if (!filter.shouldBlock(null)) passed++; else failed++;

        if (filter.shouldBlock("CDN.DoubleClick.NET.")) passed++; else failed++;
        if (!filter.shouldBlock("notdoubleclick.net")) passed++; else failed++;
        if (!filter.shouldBlock("doubleclick.net.example.org")) passed++; else failed++;
        if (!filter.isValidUrl("https://")) passed++; else failed++;
        if (!filter.isValidUrl("https:///missing-host")) passed++; else failed++;
        if (!filter.isValidUrl("https://user:password@example.org")) passed++; else failed++;
        if (!filter.isValidUrl("javascript:alert(1)")) passed++; else failed++;
        if (!filter.isValidUrl("content://example.org")) passed++; else failed++;
        if (!filter.isValidUrl("https://example.org/a b")) passed++; else failed++;
        if (filter.isValidUrl("HTTPS://example.org/path")) passed++; else failed++;

        // Test URL validation
        if (filter.isValidUrl("https://m.youtube.com")) passed++; else failed++;
        if (filter.isValidUrl("http://example.com")) passed++; else failed++;
        if (!filter.isValidUrl("ftp://files.com")) passed++; else failed++;
        if (!filter.isValidUrl("file:///etc/passwd")) passed++; else failed++;
        if (!filter.isValidUrl(null)) passed++; else failed++;

        System.out.println("Passed: " + passed + ", Failed: " + failed);
        if (failed > 0) System.exit(1);
    }
}
