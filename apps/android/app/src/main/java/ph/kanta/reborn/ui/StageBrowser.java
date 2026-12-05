package ph.kanta.reborn.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.mozilla.geckoview.AllowOrDeny;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoSession.NavigationDelegate.LoadRequest;
import org.mozilla.geckoview.GeckoSessionSettings;
import org.mozilla.geckoview.GeckoView;
import org.mozilla.geckoview.WebExtension;

import ph.kanta.reborn.R;

import java.util.List;

/** Embedded GeckoView browser with a persistent application profile. */
public final class StageBrowser extends FrameLayout {
    public static final String DEFAULT_URL = "https://m.youtube.com/@singkingkaraoke";
    private static final String PREFS = "stage_browser";
    private static final String LAST_URL = "last_url";
    private static final String FILTER_ID = "kanta-youtube-lite-filter@kanta.local";

    private static GeckoRuntime runtime;
    private static HandlerThread extensionThread;
    private static Handler extensionHandler;

    private final SharedPreferences state;
    private final EditText addressBar;
    private final TextView securityIcon;
    private final BrowserFilter filter = new BrowserFilter();
    private final GeckoView geckoView;
    private GeckoSession geckoSession;
    private final LinearLayout toolbar;
    private final TextView errorView;
    private String lastLoadedUrl;
    private Runnable closeCallback;
    private boolean released;
    private boolean filterReady;
    private boolean canGoBack;
    private boolean canGoForward;

    public StageBrowser(Context context) {
        super(context);
        setTag("kanta.stage.browser");
        state = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        lastLoadedUrl = safeRestoredUrl(state.getString(LAST_URL, DEFAULT_URL));

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);

        toolbar = new LinearLayout(context);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(8), dp(7), dp(8), dp(7));
        toolbar.setBackgroundColor(Color.rgb(18, 24, 32));

        TextView back = iconButton(context, "‹", "Go back");
        back.setOnClickListener(v -> { if (canGoBack) geckoSession.goBack(); });
        TextView forward = iconButton(context, "›", "Go forward");
        forward.setOnClickListener(v -> { if (canGoForward) geckoSession.goForward(); });

        LinearLayout addressPill = new LinearLayout(context);
        addressPill.setGravity(Gravity.CENTER_VERTICAL);
        addressPill.setPadding(dp(10), 0, dp(6), 0);
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(Color.rgb(35, 44, 55));
        pill.setCornerRadius(dp(22));
        pill.setStroke(dp(1), Color.rgb(69, 84, 99));
        addressPill.setBackground(pill);
        addressPill.setLayoutParams(new LinearLayout.LayoutParams(0, dp(44), 1));

        securityIcon = new TextView(context);
        securityIcon.setText("✓");
        securityIcon.setTextColor(Color.rgb(65, 220, 155));
        securityIcon.setTextSize(15);
        securityIcon.setGravity(Gravity.CENTER);
        addressPill.addView(securityIcon, new LinearLayout.LayoutParams(dp(26), -1));

        addressBar = new EditText(context);
        addressBar.setSingleLine(true);
        addressBar.setText(lastLoadedUrl);
        addressBar.setTextColor(Color.WHITE);
        addressBar.setHintTextColor(Color.rgb(160, 172, 185));
        addressBar.setTextSize(14);
        addressBar.setHint(context.getString(R.string.stage_browser_address_hint));
        addressBar.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        addressBar.setBackgroundColor(Color.TRANSPARENT);
        addressBar.setPadding(0, 0, dp(6), 0);
        addressPill.addView(addressBar, new LinearLayout.LayoutParams(0, -1, 1));

        TextView reload = iconButton(context, "↻", "Reload page");
        reload.setOnClickListener(v -> geckoSession.reload());
        TextView close = iconButton(context, "×", "Close stage browser");
        close.setOnClickListener(v -> { if (closeCallback != null) closeCallback.run(); });

        toolbar.addView(back);
        toolbar.addView(forward);
        toolbar.addView(addressPill);
        toolbar.addView(reload);
        toolbar.addView(close);
        root.addView(toolbar, new LinearLayout.LayoutParams(-1, -2));

        errorView = new TextView(context);
        errorView.setText("Browser content crashed. Tap to reload.");
        errorView.setTextColor(Color.WHITE);
        errorView.setTextSize(14);
        errorView.setGravity(Gravity.CENTER);
        errorView.setBackgroundColor(Color.rgb(18, 24, 32));
        errorView.setPadding(dp(24), dp(24), dp(24), dp(24));
        errorView.setVisibility(View.GONE);
        errorView.setOnClickListener(v -> {
            errorView.setVisibility(View.GONE);
            geckoSession.reload();
        });
        root.addView(errorView, new LinearLayout.LayoutParams(-1, 0, 1));

        geckoView = new GeckoView(context);
        geckoView.setViewBackend(GeckoView.BACKEND_TEXTURE_VIEW);
        geckoSession = new GeckoSession(new GeckoSessionSettings.Builder()
                .usePrivateMode(false)
                .useTrackingProtection(true)
                .suspendMediaWhenInactive(false)
                .build());
        installDelegates();
        root.addView(geckoView, new LinearLayout.LayoutParams(-1, 0, 1));
        addView(root, new FrameLayout.LayoutParams(-1, -1));

        ensureRuntime(context);
        geckoSession.open(runtime);
        geckoView.setSession(geckoSession);
        installFilterThenLoad();
    }

    private static synchronized void ensureRuntime(Context context) {
        if (runtime != null) return;
        runtime = GeckoRuntime.create(context.getApplicationContext());
        if (isAndroidEmulator()) {
            // CI runs the x86_64 emulator with SwiftShader; hardware compositing is
            // unreliable there, so force the same software path Mozilla's own
            // emulator CI uses. Physical devices keep hardware acceleration.
            runtime.getSettings().addPref(new RuntimeSettings.Pref<>("gfx.webrender.software", true));
            runtime.getSettings().addPref(new RuntimeSettings.Pref<>("layers.acceleration.disabled", true));
        }
        extensionThread = new HandlerThread("kanta-gecko-extension");
        extensionThread.start();
        extensionHandler = new Handler(extensionThread.getLooper());
    }

    private static boolean isAndroidEmulator() {
        String hardware = android.os.Build.HARDWARE;
        String fingerprint = android.os.Build.FINGERPRINT;
        return (hardware != null && (hardware.equals("goldfish") || hardware.equals("ranchu")))
                || (fingerprint != null && fingerprint.startsWith("generic"));
    }

    private void installFilterThenLoad() {
        extensionHandler.post(() -> runtime.getWebExtensionController()
                .ensureBuiltIn("resource://android/assets/stage-filter/", FILTER_ID)
                .then(new GeckoResult.OnValueListener<WebExtension, Void>() {
                    @Override public GeckoResult<Void> onValue(WebExtension extension) {
                        post(() -> { filterReady = true; loadRestoredUrl(); });
                        return GeckoResult.fromValue(null);
                    }
                }, new GeckoResult.OnExceptionListener<Void>() {
                    @Override public GeckoResult<Void> onException(Throwable error) {
                        post(() -> { filterReady = false; loadRestoredUrl(); });
                        return GeckoResult.fromValue(null);
                    }
                }));
    }

    private void installDelegates() {
        geckoSession.setNavigationDelegate(new GeckoSession.NavigationDelegate() {
            @Override public GeckoResult<AllowOrDeny> onLoadRequest(
                    GeckoSession session, LoadRequest request) {
                return isValidUrl(request.uri) ? null : GeckoResult.fromValue(AllowOrDeny.DENY);
            }
            @Override public GeckoResult<AllowOrDeny> onSubframeLoadRequest(
                    GeckoSession session, LoadRequest request) {
                return isValidUrl(request.uri) ? null : GeckoResult.fromValue(AllowOrDeny.DENY);
            }
            @Override public GeckoResult<GeckoSession> onNewSession(GeckoSession session, String uri) {
                return null;
            }
            @Override public void onCanGoBack(GeckoSession session, boolean value) {
                canGoBack = value;
            }
            @Override public void onCanGoForward(GeckoSession session, boolean value) {
                canGoForward = value;
            }
            @Override public void onLocationChange(GeckoSession session, String url,
                    List<GeckoSession.PermissionDelegate.ContentPermission> permissions,
                    Boolean hasUserGesture) {
                if (url != null && isValidUrl(url)) rememberUrl(url);
            }
        });
        geckoSession.setContentDelegate(new GeckoSession.ContentDelegate() {
            @Override public void onFullScreen(GeckoSession session, boolean fullScreen) {
                toolbar.setVisibility(fullScreen ? View.GONE : View.VISIBLE);
                if (fullScreen) getRootView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
                else getRootView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
            }
        });
    }

    private void loadRestoredUrl() {
        if (!released && filterReady) geckoSession.loadUri(lastLoadedUrl);
    }

    private TextView iconButton(Context context, String label, String description) {
        TextView button = new TextView(context);
        button.setText(label);
        button.setTextColor(Color.WHITE);
        button.setTextSize(27);
        button.setGravity(Gravity.CENTER);
        button.setContentDescription(description);
        button.setBackgroundColor(Color.TRANSPARENT);
        button.setPadding(0, 0, 0, 0);
        button.setMinWidth(dp(42));
        button.setMinHeight(dp(42));
        return button;
    }

    private boolean isValidUrl(String url) { return filter.isValidUrl(url); }

    private void rememberUrl(String url) {
        lastLoadedUrl = url;
        state.edit().putString(LAST_URL, url).apply();
        if (!url.equals(addressBar.getText().toString())) addressBar.setText(url);
        securityIcon.setText(url.startsWith("https://") ? "✓" : "i");
        securityIcon.setTextColor(url.startsWith("https://")
                ? Color.rgb(65, 220, 155) : Color.rgb(255, 194, 80));
    }

    private String safeRestoredUrl(String candidate) {
        return candidate != null && filter.isValidUrl(candidate) ? candidate : DEFAULT_URL;
    }

    public boolean isFilterReady() { return filterReady; }

    public boolean isFullscreen() { return toolbar.getVisibility() != View.VISIBLE; }

    public void setSessionActive(boolean active) {
        if (!released) geckoSession.setActive(active);
    }

    public void exitFullscreen() {
        if (isFullscreen()) geckoSession.exitFullScreen();
    }

    public void setOnCloseListener(Runnable callback) { closeCallback = callback; }

    /** Idempotent teardown. The shared GeckoRuntime remains process-scoped. */
    public void release() {
        if (released) return;
        released = true;
        closeCallback = null;
        geckoView.releaseSession();
        geckoSession.close();
    }

    private int dp(int px) {
        return (int) (px * getContext().getResources().getDisplayMetrics().density);
    }
}
