package com.ukvault.app;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.MediaDataSource;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import javax.crypto.Cipher;
import javax.crypto.CipherInputStream;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.PBEKeySpec;

/** Small settings store. PINs are never stored, only salted hashes. */
final class Store {
    static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("uk", Context.MODE_PRIVATE);
    }

    static boolean bool(Context c, String k, boolean d) { return sp(c).getBoolean(k, d); }
    static void putBool(Context c, String k, boolean v) { sp(c).edit().putBoolean(k, v).apply(); }
    static int num(Context c, String k, int d) { return sp(c).getInt(k, d); }
    static void putNum(Context c, String k, int v) { sp(c).edit().putInt(k, v).apply(); }
    static String str(Context c, String k, String d) { return sp(c).getString(k, d); }
    static void putStr(Context c, String k, String v) { sp(c).edit().putString(k, v).apply(); }

    static Set<String> set(Context c, String k) {
        return new HashSet<>(sp(c).getStringSet(k, new HashSet<String>()));
    }

    static void putSet(Context c, String k, Set<String> v) {
        sp(c).edit().putStringSet(k, v).apply();
    }

    private static byte[] hash(String pin, byte[] salt) {
        try {
            SecretKeyFactory f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            return f.generateSecret(new PBEKeySpec(pin.toCharArray(), salt, 10000, 256)).getEncoded();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static void setPin(Context c, String key, String pin) {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        sp(c).edit()
                .putString(key + "_s", Base64.encodeToString(salt, Base64.NO_WRAP))
                .putString(key + "_h", Base64.encodeToString(hash(pin, salt), Base64.NO_WRAP))
                .apply();
    }

    static boolean hasPin(Context c, String key) {
        return sp(c).getString(key + "_h", null) != null;
    }

    // ---------- face embedding (a 192-number "fingerprint" of the enrolled face) ----------

    static void putFace(Context c, float[] v) {
        StringBuilder sb = new StringBuilder();
        for (float x : v) sb.append(x).append(',');
        sp(c).edit().putString("face_emb", sb.toString()).apply();
    }

    static float[] face(Context c) {
        String s = sp(c).getString("face_emb", null);
        if (s == null || s.isEmpty()) return null;
        String[] parts = s.split(",");
        float[] v = new float[parts.length];
        try {
            for (int i = 0; i < parts.length; i++) v[i] = Float.parseFloat(parts[i]);
        } catch (Throwable t) {
            return null;
        }
        return v;
    }

    static boolean hasFace(Context c) { return face(c) != null; }

    static boolean check(Context c, String key, String pin) {
        String s = sp(c).getString(key + "_s", null);
        String h = sp(c).getString(key + "_h", null);
        if (s == null || h == null) return false;
        byte[] a = hash(pin, Base64.decode(s, Base64.NO_WRAP));
        return MessageDigest.isEqual(a, Base64.decode(h, Base64.NO_WRAP));
    }

    static File decoyFile(Context c) { return new File(c.getFilesDir(), "decoy.vid"); }

    static File wallDir(Context c) {
        File d = new File(c.getFilesDir(), "wall");
        d.mkdirs();
        return d;
    }
}

/** Holds the unlocked state while the process is alive. */
final class Session {
    static final String ACT = "com.ukvault.app.LOCK";
    static volatile boolean unlocked;

    static void lock(Context c) {
        unlocked = false;
        c.sendBroadcast(new Intent(ACT).setPackage(c.getPackageName()));
    }
}

/** AES-256 (Android Keystore key, CTR mode). Files can be read at any position, so videos can be streamed. */
final class Crypto {
    private static final String ALIAS = "uk_media_key";

    static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (!ks.containsAlias(ALIAS)) {
            KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            kg.init(new KeyGenParameterSpec.Builder(ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_CTR)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setRandomizedEncryptionRequired(false)
                    .build());
            kg.generateKey();
        }
        return (SecretKey) ks.getKey(ALIAS, null);
    }

    static void encrypt(InputStream in, File out) throws Exception {
        byte[] iv = new byte[16];
        new SecureRandom().nextBytes(iv);
        for (int i = 8; i < 16; i++) iv[i] = 0; // low 64 bits are the block counter
        Cipher c = Cipher.getInstance("AES/CTR/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key(), new IvParameterSpec(iv));
        FileOutputStream fo = new FileOutputStream(out);
        try {
            fo.write(iv);
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                byte[] o = c.update(buf, 0, n);
                if (o != null) fo.write(o);
            }
            byte[] f = c.doFinal();
            if (f != null && f.length > 0) fo.write(f);
        } finally {
            fo.close();
            in.close();
        }
    }

    private static InputStream open(File f) throws Exception {
        FileInputStream fi = new FileInputStream(f);
        byte[] iv = new byte[16];
        new DataInputStream(fi).readFully(iv);
        Cipher c = Cipher.getInstance("AES/CTR/NoPadding");
        c.init(Cipher.DECRYPT_MODE, key(), new IvParameterSpec(iv));
        return new CipherInputStream(fi, c);
    }

    static byte[] readAll(File f) throws Exception {
        InputStream in = open(f);
        try {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toByteArray();
        } finally {
            in.close();
        }
    }

    static void decryptTo(File f, OutputStream out) throws Exception {
        InputStream in = open(f);
        try {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } finally {
            in.close();
        }
    }

    static byte[] head(File f, int n) {
        Src s = null;
        try {
            s = new Src(f);
            byte[] b = new byte[n];
            int r = s.readAt(0, b, 0, n);
            if (r < n) {
                byte[] t = new byte[Math.max(r, 0)];
                System.arraycopy(b, 0, t, 0, t.length);
                return t;
            }
            return b;
        } catch (Exception e) {
            return new byte[0];
        } finally {
            if (s != null) s.close();
        }
    }

    /** Random access decrypting source for MediaPlayer and MediaMetadataRetriever. */
    static final class Src extends MediaDataSource {
        private final RandomAccessFile raf;
        private final byte[] iv = new byte[16];
        private final long len;
        private final SecretKey key;
        private long winStart = -1;
        private byte[] win;
        private int winLen;

        Src(File f) throws Exception {
            raf = new RandomAccessFile(f, "r");
            raf.readFully(iv);
            len = raf.length() - 16;
            key = key();
        }

        @Override
        public synchronized int readAt(long pos, byte[] buf, int off, int size) throws IOException {
            if (pos >= len) return -1;
            if (pos + size > len) size = (int) (len - pos);
            try {
                if (win == null || pos < winStart || pos >= winStart + winLen) {
                    long bs = pos & ~15L;
                    int want = (int) Math.min(256 * 1024, len - bs);
                    byte[] enc = new byte[want];
                    raf.seek(16 + bs);
                    raf.readFully(enc);
                    byte[] ctr = iv.clone();
                    long v = bs / 16;
                    for (int i = 15; i >= 8; i--) {
                        ctr[i] = (byte) v;
                        v >>>= 8;
                    }
                    Cipher c = Cipher.getInstance("AES/CTR/NoPadding");
                    c.init(Cipher.DECRYPT_MODE, key, new IvParameterSpec(ctr));
                    win = c.doFinal(enc);
                    winStart = bs;
                    winLen = want;
                }
                int avail = (int) (winStart + winLen - pos);
                if (size > avail) size = avail;
                System.arraycopy(win, (int) (pos - winStart), buf, off, size);
                return size;
            } catch (IOException e) {
                throw e;
            } catch (Exception e) {
                throw new IOException(e);
            }
        }

        @Override
        public long getSize() { return len; }

        @Override
        public synchronized void close() {
            try { raf.close(); } catch (IOException ignored) { }
            win = null;
        }
    }
}

/** Encrypted file list. File type is the extension: i = image, v = video, s = intruder selfie. */
final class Vfs {
    static File dir(Context c) {
        File d = new File(c.getFilesDir(), "vault");
        d.mkdirs();
        return d;
    }

    static File newFile(Context c, char type) {
        byte[] r = new byte[8];
        new SecureRandom().nextBytes(r);
        StringBuilder s = new StringBuilder();
        for (byte b : r) s.append(String.format("%02x", b));
        return new File(dir(c), s + "." + type);
    }

    static List<File> list(Context c, String types) {
        List<File> out = new ArrayList<>();
        File[] fs = dir(c).listFiles();
        if (fs != null) {
            for (File f : fs) {
                String n = f.getName();
                if (n.length() > 2 && n.charAt(n.length() - 2) == '.'
                        && types.indexOf(n.charAt(n.length() - 1)) >= 0) out.add(f);
            }
        }
        Collections.sort(out, new Comparator<File>() {
            @Override
            public int compare(File a, File b) { return Long.compare(b.lastModified(), a.lastModified()); }
        });
        return out;
    }

    static boolean isVideo(File f) { return f.getName().endsWith(".v"); }
}
