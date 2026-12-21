package com.bofa.mobile.ui.logging;

import android.content.Intent;
import android.os.Looper;
import android.widget.EditText;

import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ApplicationProvider;

import com.bofa.mobile.R;
import com.bofa.mobile.model.Account;
import com.bofa.mobile.ui.accounts.AccountsActivity;
import com.bofa.mobile.ui.common.AccountsCache;
import com.bofa.mobile.ui.login.LoginActivity;
import com.bofa.mobile.ui.transactions.TransactionHistoryActivity;
import com.bofa.mobile.ui.transfer.TransferActivity;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLog;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

/** Online IDs, account numbers, amounts and balances must not reach logcat from the screens (CWE-532). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class SensitiveLoggingTest {

    private static final String CHECKING = "104000123455";
    private static final String SAVINGS = "104000123463";
    private static final String BALANCE = "4812.33";
    private static final String AMOUNT = "731.59";
    private static final String ONLINE_ID = "pat.example";
    private static final String PASSCODE = "not-a-real-passcode";

    @Before
    public void setUp() {
        ShadowLog.clear();
        AccountsCache.set(Arrays.asList(account(CHECKING, "Advantage Checking", BALANCE),
                account(SAVINGS, "Advantage Savings", "22150.00")));
    }

    @After
    public void tearDown() {
        AccountsCache.clear();
    }

    @Test
    public void accountsScreenLogsMaskedAccountAndNoBalance() {
        AccountsActivity activity = Robolectric.buildActivity(AccountsActivity.class).setup().get();

        activity.onAccountClick(account(CHECKING, "Advantage Checking", BALANCE));

        assertMaskedOnly("AccountsActivity", "********3455", CHECKING, BALANCE);
    }

    @Test
    public void transactionHistoryLogsMaskedAccount() {
        Intent intent = new Intent(ApplicationProvider.getApplicationContext(), TransactionHistoryActivity.class);
        intent.putExtra(TransactionHistoryActivity.EXTRA_ACCOUNT, account(CHECKING, "Advantage Checking", BALANCE));

        Robolectric.buildActivity(TransactionHistoryActivity.class, intent).setup();

        assertMaskedOnly("TxnHistory", "********3455", CHECKING);
    }

    @Test
    public void transferLogsMaskedAccountsAndNoAmount() {
        TransferActivity activity = Robolectric.buildActivity(TransferActivity.class).setup().get();
        ((EditText) activity.findViewById(R.id.transfer_amount)).setText(AMOUNT);

        activity.findViewById(R.id.transfer_submit).performClick();
        ((AlertDialog) ShadowDialog.getLatestDialog()).getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        // AlertDialog delivers the button click through a posted message.
        shadowOf(Looper.getMainLooper()).idle();

        assertMaskedOnly("TransferActivity", "********3455", CHECKING, SAVINGS, AMOUNT);
        assertMaskedOnly("TransferActivity", "********3463", CHECKING, SAVINGS, AMOUNT);
    }

    @Test
    public void signInDoesNotLogOnlineIdOrPasscode() {
        LoginActivity activity = Robolectric.buildActivity(LoginActivity.class).setup().get();
        ((EditText) activity.findViewById(R.id.login_username)).setText(ONLINE_ID);
        ((EditText) activity.findViewById(R.id.login_password)).setText(PASSCODE);

        activity.findViewById(R.id.login_submit).performClick();

        for (ShadowLog.LogItem item : ShadowLog.getLogsForTag("LoginActivity")) {
            String msg = String.valueOf(item.msg);
            assertFalse("LoginActivity logged the Online ID: " + msg, msg.contains(ONLINE_ID));
            assertFalse("LoginActivity logged the passcode: " + msg, msg.contains(PASSCODE));
        }
    }

    private static void assertMaskedOnly(String tag, String expected, String... forbidden) {
        List<ShadowLog.LogItem> logs = ShadowLog.getLogsForTag(tag);
        boolean sawExpected = false;
        for (ShadowLog.LogItem item : logs) {
            String msg = String.valueOf(item.msg);
            sawExpected |= msg.contains(expected);
            for (String secret : forbidden) {
                assertFalse(tag + " logged sensitive value: " + msg, msg.contains(secret));
            }
        }
        assertTrue(tag + " did not log the masked account " + expected, sawExpected);
    }

    private static Account account(String number, String nickname, String available) {
        Account a = new Account();
        a.setAccountNumber(number);
        a.setNickname(nickname);
        a.setAvailableBalance(available);
        a.setProductCode("DDA-CHK");
        return a;
    }
}
