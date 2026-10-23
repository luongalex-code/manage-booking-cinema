package com.example.project_final_cinema.session;

import android.content.Context;
import android.util.Base64;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.nio.charset.StandardCharsets;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class SessionManagerTest {
    private Context context;
    private SessionManager session;

    @Before
    public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        session = SessionManager.getInstance(context);
        session.clearSession();
    }

    @After
    public void tearDown() {
        session.clearSession();
    }

    @Test
    public void tokenIsEncryptedAtRestAndClearedOnLogout() throws Exception {
        String token = testToken(System.currentTimeMillis() / 1000 + 600);
        session.updateSession(token);
        assertEquals(token, session.getAccessToken());
        File file = new File(context.getNoBackupFilesDir(), "session.enc");
        // Use FileInputStream so this test also runs on minSdk 24.
        byte[] bytes = new byte[(int) file.length()];
        try (java.io.FileInputStream input = new java.io.FileInputStream(file)) {
            assertEquals(bytes.length, input.read(bytes));
        }
        assertFalse(new String(bytes, StandardCharsets.UTF_8).contains(token));
        session.clearSession();
        assertNull(session.getAccessToken());
        assertFalse(file.exists());
    }

    @Test
    public void expiredAndMalformedTokensAreRejected() {
        for (String token : new String[] {"not-a-jwt", testToken(1)}) {
            try {
                session.updateSession(token);
                fail("Invalid token was accepted");
            } catch (IllegalArgumentException expected) {
                assertNull(session.getAccessToken());
            }
        }
    }

    private String testToken(long expiry) {
        int flags = Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING;
        // A synthetic token tests local storage only, not server authentication.
        return Base64.encodeToString("{\"alg\":\"HS256\"}".getBytes(StandardCharsets.UTF_8), flags)
                + "." + Base64.encodeToString(("{\"exp\":" + expiry + "}")
                        .getBytes(StandardCharsets.UTF_8), flags) + ".dGVzdA";
    }
}
