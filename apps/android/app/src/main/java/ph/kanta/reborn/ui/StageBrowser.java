package ph.kanta.reborn.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.ViewGroup;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.FrameLayout;

import ph.kanta.reborn.R;

import java.io.ByteArrayInputStream;

/**
 * A WebView overlay that occupies the Kanta Stage area.
 * 
 * <p>Integrated as a View within the Stage layers, allowing it to occupy the same
 * space as the karaoke stage while keeping shared controls (e.g., transport) visible.
 * 
 * <p>App-initiated loads and intercepted navigation accept HTTP(S) URLs only.
 * File/content access and mixed content are disabled. No JavaScript bridge or
 * URL logging is installed. The host filter is limited; it does not promise
 * ad-free playback or control of the website's media.
 */
public final class StageBrowser extends FrameLayout {
    public static final String DEFAULT_URL = "https://m.youtube.com/@singkingkaraoke";

    private WebView webView;
    private final EditText addressBar;
    private final BrowserFilter filter = new BrowserFilter();

    public StageBrowser(Context context) {
        super(context);
        // Stable tag so runtime checks and future callers can find the mounted browser.
        setTag("kanta.stage.browser");


        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);

        // Header: address bar, Go, close.
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(8), dp(8), dp(8), dp(8));
        header.setBackgroundColor(Color.parseColor("#222222"));

        addressBar = new EditText(context);
        addressBar.setHint(context.getString(R.string.stage_browser_address_hint));
        addressBar.setSingleLine(true);
        addressBar.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        addressBar.setText(DEFAULT_URL);
        addressBar.setTextColor(Color.WHITE);
        addressBar.setHintTextColor(Color.GRAY);
        addressBar.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        Button btnGo = new Button(context);
        btnGo.setText(context.getString(R.string.stage_browser_go));
        btnGo.setOnClickListener(v -> goToAddressBar());

        Button btnClose = new Button(context);
        btnClose.setText(context.getString(R.string.stage_browser_close));
        btnClose.setContentDescription("Close stage browser");
        btnClose.setOnClickListener(v -> {
            if (closeCallback != null) {
                closeCallback.run();
            }
        });

        header.addView(addressBar);
        header.addView(btnGo);
        header.addView(btnClose);
        root.addView(header);
        android.widget.TextView notice = new android.widget.TextView(context);
        notice.setText(context.getString(R.string.stage_browser_limitations));
        notice.setTextColor(Color.WHITE);
        notice.setTextSize(12);
        notice.setPadding(dp(8), 0, dp(8), dp(4));
        root.addView(notice);

        // WebView
        webView = buildWebView();
        root.addView(webView, new LinearLayout.LayoutParams(-1, 0, 1));

        addView(root, new FrameLayout.LayoutParams(-1, -1));
        webView.loadUrl(DEFAULT_URL);
    }

    private Runnable closeCallback;
    public void setOnCloseListener(Runnable callback) {
        this.closeCallback = callback;
    }

    @android.annotation.SuppressLint("SetJavaScriptEnabled")
    private WebView buildWebView() {
        WebView wv = new WebView(getContext());
        WebSettings settings = wv.getSettings();
        
        // JS is required for m.youtube.com. 
        // Lint exception: Remote untrusted content IS loaded; however, no JS bridge is established.
        settings.setJavaScriptEnabled(true); 
        settings.setDomStorageEnabled(true);
        
        // Strict security
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        
        WebView.setWebContentsDebuggingEnabled(false);
        wv.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String url = request.getUrl().toString();
                if (!isValidUrl(url)) {
                    return true; // Block non-http/https
                }
                return false;
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return !isValidUrl(url);
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if (!isValidUrl(request.getUrl().toString())) {
                    return new WebResourceResponse(
                            "text/plain", "UTF-8", new ByteArrayInputStream(new byte[0]));
                }
                String host = request.getUrl().getHost();
                if (filter.shouldBlock(host)) {
                    return new WebResourceResponse(
                            "text/plain", "UTF-8", new ByteArrayInputStream(new byte[0]));
                }
                return super.shouldInterceptRequest(view, request);
            }
        });
        return wv;
    }

    private boolean isValidUrl(String url) {
        return filter.isValidUrl(url);
    }

    private void goToAddressBar() {
        String url = addressBar.getText().toString().trim();
        if (url.isEmpty()) return;
        if (!url.matches("^[a-zA-Z][a-zA-Z0-9+.-]*:.*")) url = "https://" + url;
        if (isValidUrl(url) && webView != null) {
            webView.loadUrl(url);
        } else {
            addressBar.setError(getContext().getString(R.string.stage_browser_invalid_url));
        }
    }

    /** Idempotent teardown; detach the WebView before destroying its native resources. */
    public void release() {
        closeCallback = null;
        if (webView != null) {
            webView.stopLoading();
            webView.onPause();
            if (webView.getParent() instanceof ViewGroup) {
                ((ViewGroup) webView.getParent()).removeView(webView);
            }
            webView.removeAllViews();
            webView.destroy();
            webView = null;
        }
    }

    private int dp(int px) {
        return (int) (px * getContext().getResources().getDisplayMetrics().density);
    }
}
