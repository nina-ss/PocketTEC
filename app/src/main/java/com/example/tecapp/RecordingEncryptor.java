package com.example.tecapp;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;

/**
 * Encrypts a recording so only the holder of the IonoWatch private key can read it (hybrid
 * encryption: a fresh AES-256-GCM key per file, wrapped with the team's RSA-OAEP public key).
 * Decrypt with tools/ionowatch_crypto.py. Pure Java (platform crypto only), so it is unit tested.
 *
 * File format, version 1 (all integers big-endian):
 * <pre>
 *   "IONOWATCH-ENC"           13 bytes, magic
 *   version                   1 byte  (= 1)
 *   key id                    8 bytes, first 8 bytes of SHA-256(public key DER)
 *   name length, name         u16 + UTF-8, original file name
 *   wrapped key length, key   u16 + RSA-OAEP(SHA-256, MGF1-SHA-256) of the 32-byte AES key
 *   nonce                     12 bytes
 *   ciphertext + tag          rest of file, AES-256-GCM, 128-bit tag, AAD = all bytes above
 * </pre>
 */
final class RecordingEncryptor {

    static final byte[] MAGIC = "IONOWATCH-ENC".getBytes(StandardCharsets.US_ASCII);
    static final int VERSION = 1;
    static final String EXTENSION = ".enc";
    static final int MIN_RSA_BITS = 3072;

    private static final OAEPParameterSpec OAEP = new OAEPParameterSpec(
            "SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT);

    private RecordingEncryptor() {}

    /** Parses a PEM "PUBLIC KEY" (X.509 SubjectPublicKeyInfo); returns null if it isn't one. */
    static PublicKey parsePublicKey(String pem) {
        if (pem == null) return null;
        int begin = pem.indexOf("-----BEGIN PUBLIC KEY-----");
        int end = pem.indexOf("-----END PUBLIC KEY-----");
        if (begin < 0 || end < begin) return null;
        String body = pem.substring(begin + 26, end).replaceAll("\\s", "");
        try {
            PublicKey key = KeyFactory.getInstance("RSA")
                    .generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(body)));
            if (((RSAPublicKey) key).getModulus().bitLength() < MIN_RSA_BITS) return null;
            return key;
        } catch (GeneralSecurityException | IllegalArgumentException | ClassCastException e) {
            return null;
        }
    }

    /** Short id of a public key, stored in the file so the decrypt script can check the key. */
    static byte[] keyId(PublicKey key) throws GeneralSecurityException {
        return Arrays.copyOf(MessageDigest.getInstance("SHA-256").digest(key.getEncoded()), 8);
    }

    /** Reads {@code in} to the end and writes its encrypted form to {@code out}. Closes neither. */
    static void encrypt(PublicKey publicKey, String originalName, InputStream in, OutputStream out)
            throws GeneralSecurityException, IOException {
        KeyGenerator kg = KeyGenerator.getInstance("AES");
        kg.init(256);
        SecretKey aesKey = kg.generateKey();

        Cipher rsa = Cipher.getInstance("RSA/ECB/OAEPPadding");
        rsa.init(Cipher.ENCRYPT_MODE, publicKey, OAEP);
        byte[] wrapped = rsa.doFinal(aesKey.getEncoded());

        byte[] nonce = new byte[12];
        new SecureRandom().nextBytes(nonce);

        ByteArrayOutputStream headerBytes = new ByteArrayOutputStream();
        DataOutputStream header = new DataOutputStream(headerBytes);
        byte[] name = originalName.getBytes(StandardCharsets.UTF_8);
        header.write(MAGIC);
        header.writeByte(VERSION);
        header.write(keyId(publicKey));
        header.writeShort(name.length);
        header.write(name);
        header.writeShort(wrapped.length);
        header.write(wrapped);
        header.write(nonce);
        header.flush();
        byte[] aad = headerBytes.toByteArray();
        out.write(aad);

        Cipher gcm = Cipher.getInstance("AES/GCM/NoPadding");
        gcm.init(Cipher.ENCRYPT_MODE, aesKey, new GCMParameterSpec(128, nonce));
        gcm.updateAAD(aad);
        byte[] buf = new byte[64 * 1024];
        int n;
        while ((n = in.read(buf)) > 0) {
            byte[] chunk = gcm.update(buf, 0, n);
            if (chunk != null) out.write(chunk);
        }
        out.write(gcm.doFinal());
        out.flush();
    }
}
