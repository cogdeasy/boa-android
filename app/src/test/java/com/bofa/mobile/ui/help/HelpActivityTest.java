package com.bofa.mobile.ui.help;

import android.content.Intent;
import android.net.Uri;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import androidx.test.core.app.ApplicationProvider;

import com.bofa.mobile.R;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowWebView;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class HelpActivityTest {

    private static final String BUNDLED = "file:///android_asset/help/index.html";
    private static final String ATTACKER = "https://mallory.example/help.html";

    private static WebView launch(Intent intent) {
        HelpActivity activity = Robolectric.buildActivity(HelpActivity.class, intent).setup().get();
        return activity.findViewById(R.id.help_webview);
    }

    private static Intent deepLink(String url) {
        Uri link = new Uri.Builder().scheme("bofa").authority("help").appendQueryParameter("url", url).build();
        return new Intent(Intent.ACTION_VIEW, link, ApplicationProvider.getApplicationContext(), HelpActivity.class);
    }

    private static Intent withExtra(String url) {
        return new Intent(ApplicationProvider.getApplicationContext(), HelpActivity.class).putExtra("url", url);
    }

    private static String loaded(WebView webView) {
        return Shadows.shadowOf(webView).getLastLoadedUrl();
    }

    @Test
    public void noUrlLoadsBundledPageWithBridge() {
        WebView webView = launch(new Intent(ApplicationProvider.getApplicationContext(), HelpActivity.class));

        assertEquals(BUNDLED, loaded(webView));
        assertNotNull(Shadows.shadowOf(webView).getJavascriptInterface("BoaBridge"));
    }

    @Test
    public void deepLinkToUnknownHostFallsBackToBundledPage() {
        assertEquals(BUNDLED, loaded(launch(deepLink(ATTACKER))));
    }

    @Test
    public void extraToUnknownHostFallsBackToBundledPage() {
        assertEquals(BUNDLED, loaded(launch(withExtra(ATTACKER))));
    }

    @Test
    public void nonHttpsAndNonHelpAssetUrlsFallBackToBundledPage() {
        String[] rejected = {
                "http://mallory.example/",
                "javascript:alert(1)",
                "data:text/html,<script>BoaBridge.getDisplayName()</script>",
                "content://com.mallory.provider/help.html",
                "file:///data/data/com.bofa.mobile/shared_prefs/boa_session.xml",
                "file:///android_asset/help/../../data/data/com.bofa.mobile/shared_prefs/boa_session.xml",
                "file:///android_asset/help/%2e%2e/secret.html",
                "file://mallory.example/android_asset/help/index.html",
                "file:///android_asset/other/index.html",
        };
        for (String url : rejected) {
            assertEquals(url, BUNDLED, loaded(launch(deepLink(url))));
            assertEquals(url, BUNDLED, loaded(launch(withExtra(url))));
        }
    }

    @Test
    public void bridgeExposesOnlyDisplayName() {
        List<String> exposed = new ArrayList<>();
        for (Method method : HelpActivity.HelpBridge.class.getDeclaredMethods()) {
            if (method.isAnnotationPresent(JavascriptInterface.class)) {
                exposed.add(method.getName());
            }
        }
        assertEquals(Collections.singletonList("getDisplayName"), exposed);
    }

    @Test
    public void fileAccessIsDisabled() {
        WebView webView = launch(new Intent(ApplicationProvider.getApplicationContext(), HelpActivity.class));

        assertFalse(webView.getSettings().getAllowFileAccess());
        assertFalse(webView.getSettings().getAllowUniversalAccessFromFileURLs());
        assertFalse(webView.getSettings().getAllowFileAccessFromFileURLs());
    }

    @Test
    public void navigationAwayFromBundledPageIsBlocked() {
        WebView webView = launch(new Intent(ApplicationProvider.getApplicationContext(), HelpActivity.class));
        ShadowWebView shadow = Shadows.shadowOf(webView);

        assertTrue(shadow.getWebViewClient().shouldOverrideUrlLoading(webView, ATTACKER));
        assertFalse(shadow.getWebViewClient().shouldOverrideUrlLoading(webView, BUNDLED));
    }

    @Test
    public void remotePagesMustBeHttpsOnAnAllowedHost() {
        Set<String> hosts = Collections.singleton("help.bank.example");

        assertTrue(HelpActivity.isAllowedRemotePage("https://help.bank.example/articles/1?x=1", hosts));
        assertTrue(HelpActivity.isAllowedRemotePage("https://HELP.bank.example:443/", hosts));

        String[] rejected = {
                "http://help.bank.example/",
                "https://mallory.example/",
                "https://help.bank.example.mallory.example/",
                "https://mallory.example/?help.bank.example",
                "https://help.bank.example@mallory.example/",
                "https://mallory.example\\@help.bank.example/",
                "https://help.bank.example:8443/",
                "//help.bank.example/",
                "javascript://help.bank.example/%0aalert(1)",
        };
        for (String url : rejected) {
            assertFalse(url, HelpActivity.isAllowedRemotePage(url, hosts));
            assertEquals(url, BUNDLED, HelpActivity.sanitizeUrl(url, hosts));
        }
        assertFalse(HelpActivity.isAllowedRemotePage("https://help.bank.example/", Collections.<String>emptySet()));
    }

    @Test
    public void bundledHelpPagesAreAccepted() {
        assertTrue(HelpActivity.isBundledPage("file:///android_asset/help/transfers.html"));
        assertTrue(HelpActivity.isBundledPage("file:///android_asset/help/topics/bill-pay.html#fees"));
        assertEquals(BUNDLED, loaded(launch(deepLink(BUNDLED))));
    }
}
