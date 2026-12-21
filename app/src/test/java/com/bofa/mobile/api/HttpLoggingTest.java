package com.bofa.mobile.api;

import com.bofa.mobile.model.Account;
import com.bofa.mobile.session.SessionManager;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLog;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import okhttp3.OkHttpClient;
import retrofit2.Response;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** HTTP traffic (credentials, client key, account data) must not be written to the log (CWE-532, BOF-22). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class HttpLoggingTest {

    private static final String AUTHORIZATION = "Basic ZGFuYS53aGl0ZmllbGQ6V2VsY29tZTEh";

    private final List<String> jvmLog = new ArrayList<>();
    private final Handler jvmHandler = new Handler() {
        @Override
        public void publish(LogRecord record) {
            jvmLog.add(String.valueOf(record.getMessage()));
        }

        @Override
        public void flush() {
        }

        @Override
        public void close() {
        }
    };

    @Before
    public void setUp() {
        // Off Android, OkHttp's logger writes to java.util.logging instead of android.util.Log.
        Logger.getLogger(OkHttpClient.class.getName()).addHandler(jvmHandler);
        SessionManager.get().setCredentials("dana.whitfield", "Welcome1!", false);
        ShadowLog.clear();
    }

    @After
    public void tearDown() {
        Logger.getLogger(OkHttpClient.class.getName()).removeHandler(jvmHandler);
        SessionManager.get().signOut();
    }

    @Test
    public void accountsCallLogsNoCredentialsOrAccountData() throws Exception {
        Response<List<Account>> response = ApiClient.coreBanking().getAccounts("100000001").execute();
        assertTrue(response.isSuccessful());
        String accountNumber = response.body().get(0).getAccountNumber();
        assertEquals(12, accountNumber.length());

        List<String> lines = new ArrayList<>(jvmLog);
        for (ShadowLog.LogItem item : ShadowLog.getLogs()) {
            lines.add(String.valueOf(item.msg));
        }
        for (String line : lines) {
            assertFalse("Logged the Authorization header: " + line, line.contains(AUTHORIZATION));
            assertFalse("Logged the client key: " + line, line.contains("X-BOA-Client-Key"));
            assertFalse("Logged a full account number: " + line, line.contains(accountNumber));
        }
    }
}
