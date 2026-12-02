package com.securestorage.service.crypto;

import org.springframework.stereotype.Service;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;

import java.security.spec.KeySpec;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;


@Service
public class SymmetricEncryptionService {

    public SecretKey deriveKeyFromPassword(String password, String salt) {
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            KeySpec spec = new PBEKeySpec(password.toCharArray(), salt.getBytes(), 65536, 256);
            SecretKey tmp = factory.generateSecret(spec);
            return new SecretKeySpec(tmp.getEncoded(), "AES");
        } catch (Exception e) {
            throw new RuntimeException("Error deriving key from password", e);
        }
    }

    public SecretKey generateKey(String algorithm, int keysize) {
        try {
            KeyGenerator keyGen = KeyGenerator.getInstance(algorithm);
            keyGen.init(keysize, new SecureRandom());
            return keyGen.generateKey();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("Error generating symmetric key", e);
        }
    }

    public byte[] encrypt(byte[] data, SecretKey key, String algorithm) {
        return processCipher(data, key, algorithm, Cipher.ENCRYPT_MODE);
    }

    public byte[] decrypt(byte[] data, SecretKey key, String algorithm) {
        return processCipher(data, key, algorithm, Cipher.DECRYPT_MODE);
    }

    public SecretKey getSecretKeyFromBytes(byte[] keyBytes, String algorithm) {
        return new SecretKeySpec(keyBytes, algorithm);
    }

    private byte[] processCipher(byte[] data, SecretKey key, String algorithm, int mode) {
        try {
            Cipher cipher = Cipher.getInstance(algorithm);
            cipher.init(mode, key);
            return cipher.doFinal(data);
        } catch (Exception e) {
            throw new RuntimeException("Error processing symmetric cipher", e);
        }
    }
}
