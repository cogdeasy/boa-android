package com.bofa.mobile.ui.help;

import android.annotation.SuppressLint;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.appcompat.app.AppCompatActivity;

import com.bofa.mobile.R;
import com.bofa.mobile.session.SessionManager;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Help centre. Shows bundled content by default; marketing and servicing links open
 * bofa://help?url=... to show a specific article.
 *
 * <p>This activity is exported, so the requested address is untrusted. Only bundled help pages and
 * https pages on {@link #ALLOWED_HOSTS} are shown; anything else falls back to the bundled index.
 * The JavaScript bridge is attached only when the bundled content is shown.
 */
public class HelpActivity extends AppCompatActivity {

    public static final String EXTRA_URL = "url";
    private static final String DEFAULT_URL = "file:///android_asset/help/index.html";

    private static final Pattern BUNDLED_PAGE = Pattern.compile(
            "file:///android_asset/help/[A-Za-z0-9_-]+(/[A-Za-z0-9_-]+)*\\.html(#[A-Za-z0-9_-]*)?");

    /** Exact lower-case https hosts that may serve help articles. */
    static final Set<String> ALLOWED_HOSTS = Collections.emptySet();

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_help);

        String url = resolveUrl();
        final boolean bundled = isBundledPage(url);

        WebView webView = findViewById(R.id.help_webview);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String target) {
                return !(bundled ? isBundledPage(target) : isAllowedRemotePage(target, ALLOWED_HOSTS));
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return shouldOverrideUrlLoading(view, request.getUrl().toString());
            }
        });
        if (bundled) {
            webView.addJavascriptInterface(new HelpBridge(), "BoaBridge");
        }

        webView.loadUrl(url);
    }

    private String resolveUrl() {
        Uri data = getIntent().getData();
        String requested = data != null && data.isHierarchical() ? data.getQueryParameter("url") : null;
        if (requested == null) {
            requested = getIntent().getStringExtra(EXTRA_URL);
        }
        return sanitizeUrl(requested, ALLOWED_HOSTS);
    }

    /** Returns {@code requested} if it may be shown in the help WebView, otherwise the bundled index. */
    static String sanitizeUrl(String requested, Set<String> allowedHosts) {
        if (isBundledPage(requested) || isAllowedRemotePage(requested, allowedHosts)) {
            return requested;
        }
        return DEFAULT_URL;
    }

    static boolean isBundledPage(String url) {
        return url != null && BUNDLED_PAGE.matcher(url).matches();
    }

    static boolean isAllowedRemotePage(String url, Set<String> allowedHosts) {
        if (url == null) {
            return false;
        }
        URI uri;
        try {
            uri = new URI(url);
        } catch (URISyntaxException e) {
            return false;
        }
        String host = uri.getHost();
        return "https".equalsIgnoreCase(uri.getScheme())
                && host != null
                && allowedHosts.contains(host.toLowerCase(Locale.US))
                && uri.getRawUserInfo() == null
                && (uri.getPort() == -1 || uri.getPort() == 443);
    }

    /** Lets the bundled help page personalise its content. */
    static class HelpBridge {
        @JavascriptInterface
        public String getDisplayName() {
            return SessionManager.get().getDisplayName();
        }
    }
}
