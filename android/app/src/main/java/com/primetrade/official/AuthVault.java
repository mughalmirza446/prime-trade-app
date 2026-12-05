package com.primetrade.official;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONObject;

import java.nio.ByteBuffer;
import java.security.KeyStore;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

public final class AuthVault {
    private static final String PREFS = "pt_native_auth";
    private static final String CREDENTIALS_BLOB_PREF = "auth_blob";
    private static final String ALIAS = "prime_trade_native_auth_v1";

    private AuthVault() {}

    public static void save(Context context, String sessionKey, String cookie) throws Exception {
        JSONObject value = new JSONObject();
        value.put("session", sessionKey == null ? "" : sessionKey);
        value.put("cookie", cookie == null ? "" : cookie);
        byte[] encrypted = encrypt(value.toString().getBytes("UTF-8"));
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        prefs.edit().putString(CREDENTIALS_BLOB_PREF, Base64.encodeToString(encrypted, Base64.NO_WRAP)).apply();
    }

    public static JSONObject read(Context context) {
        try {
            String encoded = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(CREDENTIALS_BLOB_PREF, "");
            if (encoded == null || encoded.isEmpty()) return null;
            byte[] plain = decrypt(Base64.decode(encoded, Base64.NO_WRAP));
            return new JSONObject(new String(plain, "UTF-8"));
        } catch (Exception ignored) {
            return null;
        }
    }

    public static boolean hasCredentials(Context context) {
        JSONObject value = read(context);
        return value != null
                && value.optString("session").length() > 8
                && value.optString("cookie").length() > 8;
    }

    public static void clear(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(CREDENTIALS_BLOB_PREF).apply();
    }

    private static byte[] encrypt(byte[] plain) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, getKey());
        byte[] iv = cipher.getIV();
        byte[] ciphertext = cipher.doFinal(plain);
        return ByteBuffer.allocate(4 + iv.length + ciphertext.length)
                .putInt(iv.length).put(iv).put(ciphertext).array();
    }

    private static byte[] decrypt(byte[] packed) throws Exception {
        ByteBuffer buffer = ByteBuffer.wrap(packed);
        int ivLength = buffer.getInt();
        if (ivLength < 12 || ivLength > 16 || buffer.remaining() <= ivLength) {
            throw new IllegalArgumentException("Stored sign-in data is invalid.");
        }
        byte[] iv = new byte[ivLength];
        buffer.get(iv);
        byte[] ciphertext = new byte[buffer.remaining()];
        buffer.get(ciphertext);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, getKey(), new GCMParameterSpec(128, iv));
        return cipher.doFinal(ciphertext);
    }

    private static SecretKey getKey() throws Exception {
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);
        if (keyStore.containsAlias(ALIAS)) {
            return ((SecretKey) keyStore.getKey(ALIAS, null));
        }
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore"); // mobsf-ignore: hardcoded_api_key
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build());
        return generator.generateKey();
    }
}
