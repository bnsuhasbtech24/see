package com.securestorage.service.crypto;

import org.springframework.stereotype.Service;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.util.Base64;

@Service
public class HashAndSignatureService {

    private static final String HASH_ALGO = "SHA-256";
    private static final String SIGN_ALGO = "SHA256withRSA";

    public String generateSHA256(byte[] data) {
        try {
            MessageDigest digest = MessageDigest.getInstance(HASH_ALGO);
            byte[] encodedhash = digest.digest(data);
            return bytesToHex(encodedhash);
        } catch (Exception e) {
            throw new RuntimeException("Error calculating SHA-256 hash", e);
        }
    }

    public String generateSignature(byte[] data, PrivateKey privateKey) {
        try {
            Signature signature = Signature.getInstance(SIGN_ALGO);
            signature.initSign(privateKey);
            signature.update(data);
            byte[] sigBytes = signature.sign();
            return Base64.getEncoder().encodeToString(sigBytes);
        } catch (Exception e) {
            throw new RuntimeException("Error generating digital signature", e);
        }
    }

    public boolean verifySignature(byte[] data, String signatureStr, PublicKey publicKey) {
        try {
            Signature signature = Signature.getInstance(SIGN_ALGO);
            signature.initVerify(publicKey);
            signature.update(data);
            byte[] sigBytes = Base64.getDecoder().decode(signatureStr);
            return signature.verify(sigBytes);
        } catch (Exception e) {
            throw new RuntimeException("Error verifying digital signature", e);
        }
    }

    private String bytesToHex(byte[] hash) {
        StringBuilder hexString = new StringBuilder(2 * hash.length);
        for (int i = 0; i < hash.length; i++) {
            String hex = Integer.toHexString(0xff & hash[i]);
            if(hex.length() == 1) {
                hexString.append('0');
            }
            hexString.append(hex);
        }
        return hexString.toString();
    }
}
