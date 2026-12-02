package com.securestorage.service.auth;

import com.securestorage.model.User;
import com.securestorage.repository.UserRepository;
import dev.samstevens.totp.code.CodeVerifier;
import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.code.DefaultCodeVerifier;
import dev.samstevens.totp.code.HashingAlgorithm;
import dev.samstevens.totp.exceptions.QrGenerationException;
import dev.samstevens.totp.qr.QrData;
import dev.samstevens.totp.qr.QrGenerator;
import dev.samstevens.totp.qr.ZxingPngQrGenerator;
import dev.samstevens.totp.secret.DefaultSecretGenerator;
import dev.samstevens.totp.secret.SecretGenerator;
import dev.samstevens.totp.time.SystemTimeProvider;
import dev.samstevens.totp.time.TimeProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import dev.samstevens.totp.util.Utils;
import java.util.HashMap;
import java.util.Map;

@Service
@Transactional
public class TwoFactorAuthService {

    @Autowired
    private UserRepository userRepository;

    public Map<String, String> generateQrCode(User user) throws QrGenerationException {
        SecretGenerator secretGenerator = new DefaultSecretGenerator();
        String secret = secretGenerator.generate();
        
        user.setMfaSecret(secret);
        userRepository.save(user);
        
        QrData data = new QrData.Builder()
                .label(user.getEmail())
                .secret(secret)
                .issuer("SecureTransfer")
                .algorithm(HashingAlgorithm.SHA1)
                .digits(6)
                .period(30)
                .build();
        
        QrGenerator generator = new ZxingPngQrGenerator();
        byte[] imageData = generator.generate(data);
        String mimeType = generator.getImageMimeType();
        String dataUri = Utils.getDataUriForImage(imageData, mimeType);
        
        Map<String, String> result = new HashMap<>();
        result.put("qrCode", dataUri);
        result.put("secret", secret); // Only for manual entry if camera fails
        return result;
    }

    public boolean verifyCode(String secret, String code) {
        TimeProvider timeProvider = new SystemTimeProvider();
        CodeVerifier verifier = new DefaultCodeVerifier(new DefaultCodeGenerator(), timeProvider);
        return verifier.isValidCode(secret, code);
    }
}
