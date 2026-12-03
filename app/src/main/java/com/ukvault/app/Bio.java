package com.ukvault.app;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyPermanentlyInvalidatedException;
import android.security.keystore.KeyProperties;

import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

/**
 * Notices when a fingerprint or face is added to the phone.
 * Android breaks this key on its own when the enrolled biometrics change, so a broken key means "someone added one".
 */
final class Bio {
    private static final String ALIAS = "uk_bio_watch";

    private static KeyStore ks() throws Exception {
        KeyStore k = KeyStore.getInstance("AndroidKeyStore");
        k.load(null);
        return k;
    }

    /** Creates the key if it is missing. Needs at least one fingerprint or face on the phone. */
    static void ensure(Context c) {
        try {
            KeyStore k = ks();
            if (k.containsAlias(ALIAS)) return;
            KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            kg.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_CBC)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_PKCS7)
                    .setUserAuthenticationRequired(true)
                    .setInvalidatedByBiometricEnrollment(true)
                    .build());
            kg.generateKey();
            Store.putBool(c, "bio_watch", true);
        } catch (Throwable ignored) { }
    }

    /** True when fingerprints or faces on the phone changed since the vault last trusted them. */
    static boolean changed(Context c) {
        if (!Store.bool(c, "bio_watch", false)) return false;
        try {
            KeyStore k = ks();
            if (!k.containsAlias(ALIAS)) return true;
            SecretKey key = (SecretKey) k.getKey(ALIAS, null);
            Cipher ci = Cipher.getInstance("AES/CBC/PKCS7Padding");
            ci.init(Cipher.ENCRYPT_MODE, key);
            return false;
        } catch (KeyPermanentlyInvalidatedException e) {
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Trusts the fingerprints and faces that are on the phone now. */
    static void reset(Context c) {
        try { ks().deleteEntry(ALIAS); } catch (Throwable ignored) { }
        Store.putBool(c, "bio_watch", false);
        ensure(c);
    }
}
