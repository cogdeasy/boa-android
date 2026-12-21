package com.bofa.mobile.api;

import android.content.res.XmlResourceParser;

import com.bofa.mobile.R;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.xmlpull.v1.XmlPullParser;

import javax.net.ssl.SSLException;
import javax.net.ssl.SSLPeerUnverifiedException;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.tls.HandshakeCertificates;
import okhttp3.tls.HeldCertificate;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.fail;

/** The API client must validate server certificates and hostnames in every build (CWE-295, BOF-22). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class TlsValidationTest {

    private MockWebServer server;

    @Before
    public void setUp() {
        server = new MockWebServer();
        server.enqueue(new MockResponse().setBody("[]"));
    }

    @After
    public void tearDown() throws Exception {
        server.shutdown();
    }

    /** The ApiClient TLS configuration without the flavour's backend interceptors. */
    private static OkHttpClient.Builder apiClientTls() {
        OkHttpClient.Builder builder = ApiClient.get().httpClient().newBuilder();
        builder.interceptors().clear();
        return builder;
    }

    @Test
    public void selfSignedServerCertificateIsRejected() throws Exception {
        HeldCertificate selfSigned = new HeldCertificate.Builder()
                .commonName("localhost")
                .addSubjectAlternativeName(server.getHostName())
                .build();
        server.useHttps(new HandshakeCertificates.Builder()
                .heldCertificate(selfSigned)
                .build()
                .sslSocketFactory(), false);
        server.start();

        try {
            apiClientTls().build()
                    .newCall(new Request.Builder().url(server.url("/api/v1/accounts")).build())
                    .execute();
            fail("Connected to a server presenting a self-signed certificate");
        } catch (SSLException expected) {
            assertEquals(0, server.getRequestCount());
        }
    }

    @Test
    public void certificateForAnotherHostIsRejected() throws Exception {
        HeldCertificate root = new HeldCertificate.Builder().certificateAuthority(0).build();
        HeldCertificate otherHost = new HeldCertificate.Builder()
                .commonName("intercept.example.com")
                .addSubjectAlternativeName("intercept.example.com")
                .signedBy(root)
                .build();
        server.useHttps(new HandshakeCertificates.Builder()
                .heldCertificate(otherHost)
                .build()
                .sslSocketFactory(), false);
        server.start();

        // Trust the issuer, so that only the hostname check stands between the client and the server.
        HandshakeCertificates trustsRoot = new HandshakeCertificates.Builder()
                .addTrustedCertificate(root.certificate())
                .build();
        OkHttpClient client = apiClientTls()
                .sslSocketFactory(trustsRoot.sslSocketFactory(), trustsRoot.trustManager())
                .build();

        try {
            client.newCall(new Request.Builder().url(server.url("/api/v1/accounts")).build()).execute();
            fail("Connected to a server whose certificate names another host");
        } catch (SSLPeerUnverifiedException expected) {
            assertEquals(0, server.getRequestCount());
        }
    }

    @Test
    public void userInstalledCertificateAuthoritiesAreTrustedOnlyInDebuggableBuilds() throws Exception {
        XmlResourceParser parser = RuntimeEnvironment.application.getResources()
                .getXml(R.xml.network_security_config);
        boolean inDebugOverrides = false;
        for (int event = parser.getEventType(); event != XmlPullParser.END_DOCUMENT; event = parser.next()) {
            if (event == XmlPullParser.START_TAG && "debug-overrides".equals(parser.getName())) {
                inDebugOverrides = true;
            } else if (event == XmlPullParser.END_TAG && "debug-overrides".equals(parser.getName())) {
                inDebugOverrides = false;
            } else if (event == XmlPullParser.START_TAG && "certificates".equals(parser.getName())) {
                String src = parser.getAttributeValue(null, "src");
                assertFalse("User-installed CAs trusted outside <debug-overrides>",
                        "user".equals(src) && !inDebugOverrides);
            }
        }
    }
}
