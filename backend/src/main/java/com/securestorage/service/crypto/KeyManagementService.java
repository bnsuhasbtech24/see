package com.securestorage.service.crypto;

import com.securestorage.model.EncryptionKey;
import com.securestorage.model.File;
import com.securestorage.model.User;
import com.securestorage.model.UserKey;
import com.securestorage.repository.EncryptionKeyRepository;
import com.securestorage.repository.UserKeyRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import javax.crypto.SecretKey;
import java.security.KeyPair;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.util.Base64;

@Service
@Transactional
public class KeyManagementService {

    @Autowired
    private UserKeyRepository userKeyRepository;

    @Autowired
    private EncryptionKeyRepository encryptionKeyRepository;

    @Autowired
    private AsymmetricEncryptionService asymmetricService;

    @Autowired
    private SymmetricEncryptionService symmetricService;

    @Value("${app.crypto.master-secret}")
    private String masterSecret;

    public void initializeUserKeys(User user) {
        if (userKeyRepository.findByUserId(user.getId()).isPresent()) {
            return;
        }

        KeyPair keyPair = asymmetricService.generateKeyPair();
        String pubKeyStr = asymmetricService.encodeKey(keyPair.getPublic());
        String privKeyStr = asymmetricService.encodeKey(keyPair.getPrivate());

        // Encrypt private key using system master key (AES 256 requires 32 bytes)
        byte[] masterKeyBytes = padOrTruncate(masterSecret.getBytes(), 32);
        SecretKey masterKey = symmetricService.getSecretKeyFromBytes(masterKeyBytes, "AES");
        byte[] encryptedPrivKeyBytes = symmetricService.encrypt(privKeyStr.getBytes(), masterKey, "AES");
        String encryptedPrivKeyStr = Base64.getEncoder().encodeToString(encryptedPrivKeyBytes);

        UserKey userKey = UserKey.builder()
                .user(user)
                .publicKey(pubKeyStr)
                .encryptedPrivateKey(encryptedPrivKeyStr)
                .build();
        
        userKeyRepository.save(userKey);
    }

    public PublicKey getUserPublicKey(String userId) {
        UserKey userKey = userKeyRepository.findByUserId(userId)
                .orElseThrow(() -> new IllegalArgumentException("User keys not found"));
        return asymmetricService.getPublicKeyFromString(userKey.getPublicKey());
    }

    public PrivateKey getUserPrivateKey(String userId) {
        UserKey userKey = userKeyRepository.findByUserId(userId)
                .orElseThrow(() -> new IllegalArgumentException("User keys not found"));
        
        byte[] masterKeyBytes = padOrTruncate(masterSecret.getBytes(), 32);
        SecretKey masterKey = symmetricService.getSecretKeyFromBytes(masterKeyBytes, "AES");
        
        byte[] encryptedPrivKeyBytes = Base64.getDecoder().decode(userKey.getEncryptedPrivateKey());
        byte[] privKeyBytes = symmetricService.decrypt(encryptedPrivKeyBytes, masterKey, "AES");
        
        return asymmetricService.getPrivateKeyFromString(new String(privKeyBytes));
    }

    public void storeFileSymmetricKey(File file, int partNumber, SecretKey secretKey, String receiverUserId) {
        if (encryptionKeyRepository.findByFileIdAndPartNumberAndReceiverId(file.getId(), partNumber, receiverUserId).isPresent()) {
            return;
        }

        PublicKey receiverPubKey = getUserPublicKey(receiverUserId);
        byte[] encryptedSymKeyBytes = asymmetricService.encryptRSA(secretKey.getEncoded(), receiverPubKey);
        String encryptedSymKeyStr = Base64.getEncoder().encodeToString(encryptedSymKeyBytes);

        User receiverUser = new User();
        receiverUser.setId(receiverUserId);

        EncryptionKey encryptionKey = EncryptionKey.builder()
                .file(file)
                .receiver(receiverUser)
                .partNumber(partNumber)
                .encryptedSymmetricKey(encryptedSymKeyStr)
                .build();
        
        encryptionKeyRepository.save(encryptionKey);
    }

    public SecretKey getFileSymmetricKey(File file, int partNumber, String receiverUserId, PrivateKey receiverPrivKey, String symmetricAlgorithm) {
        EncryptionKey encryptionKey = encryptionKeyRepository.findByFileIdAndPartNumberAndReceiverId(file.getId(), partNumber, receiverUserId)
                .orElseThrow(() -> new IllegalArgumentException("Encryption key not found for file part and receiver"));

        byte[] encryptedSymKeyBytes = Base64.getDecoder().decode(encryptionKey.getEncryptedSymmetricKey());
        byte[] symKeyBytes = asymmetricService.decryptRSA(encryptedSymKeyBytes, receiverPrivKey);

        return symmetricService.getSecretKeyFromBytes(symKeyBytes, symmetricAlgorithm);
    }

    private byte[] padOrTruncate(byte[] in, int length) {
        byte[] out = new byte[length];
        System.arraycopy(in, 0, out, 0, Math.min(in.length, length));
        return out;
    }
}
