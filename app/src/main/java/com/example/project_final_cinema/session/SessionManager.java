package com.example.project_final_cinema.session;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;
import android.util.Base64;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONObject;

public final class SessionManager {
    private static final String KEY_ALIAS = "cineapp.session.aes";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static volatile SessionManager instance;
    private final AtomicFile sessionFile;
    private String accessToken;
    private String refreshToken;
    private long expiresAtSeconds;

    private SessionManager(Context context) {
        sessionFile = new AtomicFile(new File(context.getNoBackupFilesDir(), "session.enc"));
        loadSession();
    }

    public static SessionManager getInstance(Context context) {
        if (instance == null) {
            synchronized (SessionManager.class) {
                if (instance == null) instance = new SessionManager(context.getApplicationContext());
            }
        }
        return instance;
    }

    public synchronized String getAccessToken() {
        return expiresAtSeconds > System.currentTimeMillis() / 1000 ? accessToken : null;
    }

    public synchronized String getRefreshToken() {
        return refreshToken;
    }

    public synchronized boolean needsRefresh() {
        return expiresAtSeconds <= System.currentTimeMillis() / 1000 + 60;
    }

    public synchronized boolean hasSession() {
        return getAccessToken() != null || refreshToken != null;
    }

    public synchronized String getUserId() {
        return readClaim(accessToken, "sub");
    }

    public synchronized String getUserEmail() {
        return readClaim(accessToken, "email");
    }

    private static String readClaim(String token, String claimKey) {
        try {
            if (token == null || !token.matches("[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+")) return null;
            String[] parts = token.split("\\.");
            String payload = new String(Base64.decode(parts[1], Base64.URL_SAFE | Base64.NO_WRAP),
                    StandardCharsets.UTF_8);
            JSONObject json = new JSONObject(payload);
            String val = json.optString(claimKey, null);
            return (val == null || val.isEmpty()) ? null : val;
        } catch (Exception error) {
            return null;
        }
    }

    // Only structure/expiry are checked locally; Supabase verifies signature and permissions.
    public synchronized void updateSession(String token) {
        updateSession(token, null);
    }

    public synchronized void updateSession(String token, String newRefreshToken) {
        long expiry = readExpiry(token);
        if (expiry <= System.currentTimeMillis() / 1000) {
            throw new IllegalArgumentException("Phiên đăng nhập không hợp lệ hoặc đã hết hạn.");
        }
        FileOutputStream output = null;
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, getKey());
            JSONObject session = new JSONObject();
            session.put("access_token", token);
            if (newRefreshToken != null) session.put("refresh_token", newRefreshToken);
            byte[] encrypted = cipher.doFinal(session.toString().getBytes(StandardCharsets.UTF_8));
            byte[] iv = cipher.getIV();
            byte[] payload = ByteBuffer.allocate(4 + iv.length + encrypted.length)
                    .putInt(iv.length).put(iv).put(encrypted).array();
            output = sessionFile.startWrite();
            output.write(payload);
            sessionFile.finishWrite(output);
            accessToken = token;
            refreshToken = newRefreshToken;
            expiresAtSeconds = expiry;
        } catch (Exception error) {
            if (output != null) sessionFile.failWrite(output);
            throw new IllegalStateException("Không thể lưu phiên đăng nhập an toàn.");
        }
    }

    public synchronized void clearSession() {
        accessToken = null;
        refreshToken = null;
        expiresAtSeconds = 0;
        sessionFile.delete();
    }

    private void loadSession() {
        try {
            ByteBuffer payload = ByteBuffer.wrap(sessionFile.readFully());
            int ivLength = payload.getInt();
            if (ivLength != 12 || payload.remaining() <= ivLength) throw new IllegalArgumentException();
            byte[] iv = new byte[ivLength];
            payload.get(iv);
            byte[] encrypted = new byte[payload.remaining()];
            payload.get(encrypted);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, getKey(), new GCMParameterSpec(128, iv));
            String saved = new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
            // Read the previous access-token-only format without forcing existing users out.
            String token = saved;
            String savedRefreshToken = null;
            if (saved.startsWith("{")) {
                JSONObject session = new JSONObject(saved);
                token = session.getString("access_token");
                savedRefreshToken = session.optString("refresh_token", null);
            }
            long expiry = readExpiry(token);
            if (expiry <= 0 || (expiry <= System.currentTimeMillis() / 1000
                    && (savedRefreshToken == null || savedRefreshToken.isEmpty()))) {
                clearSession();
            } else {
                accessToken = token;
                refreshToken = savedRefreshToken;
                expiresAtSeconds = expiry;
            }
        } catch (Exception error) {
            clearSession();
        }
    }

    private static long readExpiry(String token) {
        try {
            if (token == null || !token.matches("[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+")) return 0;
            String[] parts = token.split("\\.");
            String payload = new String(Base64.decode(parts[1], Base64.URL_SAFE | Base64.NO_WRAP),
                    StandardCharsets.UTF_8);
            return new JSONObject(payload).getLong("exp");
        } catch (Exception error) {
            return 0;
        }
    }

    private static SecretKey getKey() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.containsAlias(KEY_ALIAS)) return (SecretKey) store.getKey(KEY_ALIAS, null);
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build());
        return generator.generateKey();
    }
}
