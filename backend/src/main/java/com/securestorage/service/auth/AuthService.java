package com.securestorage.service.auth;

import com.securestorage.model.Role;
import com.securestorage.model.User;
import com.securestorage.repository.RoleRepository;
import com.securestorage.repository.UserRepository;
import com.securestorage.dto.RefreshTokenRequest;
import com.securestorage.dto.TokenResponse;
import com.securestorage.dto.UserLoginRequest;
import com.securestorage.dto.UserRegisterRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.securestorage.service.user.UserService;

import com.securestorage.service.crypto.KeyManagementService;
import java.util.Map;
import org.springframework.security.core.Authentication;

/**
 * Enterprise Service Layer for Identity Lifecycle, Authentication, and Cryptographic Credential Management.
 * <p>
 * Orchestrates secure user registration, RSA/AES key pair bootstrapping, JWT token issuance,
 * session refresh workflows, OTP password reset verification, and TOTP Multi-Factor Authentication (MFA).
 * </p>
 *
 * @author SecureStorage Engineering
 * @version 2.0.0 (Enterprise Refactor)
 * @since 1.0.0
 */
@Service
@Transactional
public class AuthService {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private CustomUserDetailsService userDetailsService;

    @Autowired
    private UserService userService;

    @Autowired
    private KeyManagementService keyManagementService;

    @Autowired
    private TwoFactorAuthService twoFactorAuthService;

    // =========================================================================
    // MULTI-FACTOR AUTHENTICATION (MFA / 2FA) WORKFLOWS
    // =========================================================================

    /**
     * Validates a TOTP MFA code during login challenge and issues authenticated JWT tokens upon success.
     *
     * @param username  The username of the user undergoing MFA challenge.
     * @param code      The 6-digit TOTP code provided by the user.
     * @param ipAddress The client IP address for security audit logging.
     * @return A {@link TokenResponse} containing active access and refresh tokens.
     * @throws IllegalArgumentException If MFA is not enabled or the verification code is invalid.
     */
    public TokenResponse verifyMfaLogin(String username, String code, String ipAddress) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("Invalid username"));
        
        if (!user.isMfaEnabled()) {
            throw new IllegalArgumentException("MFA is not enabled for this user");
        }
        
        if (!twoFactorAuthService.verifyCode(user.getMfaSecret(), code)) {
            userService.recordLogin(user.getUsername(), "MFA_FAILED", ipAddress);
            throw new IllegalArgumentException("Invalid 2FA code");
        }
        
        UserDetails userDetails = userDetailsService.loadUserByUsername(user.getUsername());
        String jwt = jwtUtils.generateAccessToken(userDetails);
        String refreshToken = jwtUtils.generateRefreshToken(userDetails);

        List<String> roles = userDetails.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toList());

        userService.recordLogin(user.getUsername(), "SUCCESS", ipAddress);

        return TokenResponse.builder()
                .accessToken(jwt)
                .refreshToken(refreshToken)
                .tokenType("Bearer")
                .username(user.getUsername())
                .email(user.getEmail())
                .roles(roles)
                .mfaRequired(false)
                .build();
    }

    public Map<String, String> setup2fa(Authentication authentication) {
        try {
            User user = userRepository.findByUsername(authentication.getName())
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));
            return twoFactorAuthService.generateQrCode(user);
        } catch (Exception e) {
            throw new RuntimeException("Failed to generate QR code", e);
        }
    }

    public void enable2fa(Authentication authentication, String code) {
        User user = userRepository.findByUsername(authentication.getName())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        
        if (user.getMfaSecret() == null) {
            throw new IllegalArgumentException("2FA setup not initiated");
        }
        
        if (twoFactorAuthService.verifyCode(user.getMfaSecret(), code)) {
            user.setMfaEnabled(true);
            userRepository.save(user);
            emailService.sendGenericEmail(user.getEmail(), "2FA Enabled", "Two-Factor Authentication has been successfully enabled for your account.");
        } else {
            throw new IllegalArgumentException("Invalid 2FA code");
        }
    }

    public TokenResponse authenticateUser(UserLoginRequest loginRequest, String ipAddress) {
        String identifier = loginRequest.getUsername();
        User user = userRepository.findByUsername(identifier)
                .or(() -> userRepository.findByEmail(identifier))
                .orElseThrow(() -> new IllegalArgumentException("Invalid username or password"));

        if (!passwordEncoder.matches(loginRequest.getPassword(), user.getPasswordHash())) {
            userService.recordLogin(user.getUsername(), "FAILED", ipAddress);
            throw new IllegalArgumentException("Invalid username or password");
        }

        if (!"ACTIVE".equals(user.getStatus())) {
            userService.recordLogin(user.getUsername(), "FAILED", ipAddress);
            throw new IllegalArgumentException("User account is inactive");
        }

        UserDetails userDetails = userDetailsService.loadUserByUsername(user.getUsername());
        
        if (user.isMfaEnabled()) {
            String preAuthToken = jwtUtils.generatePreAuthToken(userDetails);
            return TokenResponse.builder()
                    .accessToken(preAuthToken)
                    .tokenType("Bearer")
                    .username(user.getUsername())
                    .mfaRequired(true)
                    .build();
        }

        String jwt = jwtUtils.generateAccessToken(userDetails);
        String refreshToken = jwtUtils.generateRefreshToken(userDetails);

        List<String> roles = userDetails.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toList());

        userService.recordLogin(user.getUsername(), "SUCCESS", ipAddress);

        return TokenResponse.builder()
                .accessToken(jwt)
                .refreshToken(refreshToken)
                .tokenType("Bearer")
                .username(user.getUsername())
                .email(user.getEmail())
                .roles(roles)
                .mfaRequired(false)
                .build();
    }

    @Autowired
    private com.securestorage.repository.VerificationCodeRepository verificationCodeRepository;
    
    @Autowired
    private com.securestorage.service.notification.EmailService emailService;

    public void sendOtp(String email) {
        if (userRepository.existsByEmail(email)) {
            throw new IllegalArgumentException("Email is already in use");
        }

        // Generate 6 digit OTP
        String otp = String.format("%06d", new java.util.Random().nextInt(999999));

        // Delete old OTPs for this email if exist
        verificationCodeRepository.deleteByEmail(email);

        com.securestorage.model.VerificationCode code = com.securestorage.model.VerificationCode.builder()
                .email(email)
                .code(otp)
                .expiresAt(java.time.LocalDateTime.now().plusMinutes(10))
                .build();
        verificationCodeRepository.save(code);

        String message = "Your SecureTransfer verification code is: " + otp + "\n\nThis code will expire in 10 minutes.";
        
        // Log OTP to console for development testing since mail server might not be running
        System.out.println("==================================================");
        System.out.println("DEVELOPMENT OTP FOR " + email + ": " + otp);
        System.out.println("==================================================");
        
        emailService.sendGenericEmail(email, "SecureTransfer Verification Code", message);
    }

    public void sendForgotPasswordOtp(String email) {
        if (!userRepository.existsByEmail(email)) {
            throw new IllegalArgumentException("No account found with that email address");
        }

        // Generate 6 digit OTP
        String otp = String.format("%06d", new java.util.Random().nextInt(999999));

        // Delete old OTPs for this email if exist
        verificationCodeRepository.deleteByEmail(email);

        com.securestorage.model.VerificationCode code = com.securestorage.model.VerificationCode.builder()
                .email(email)
                .code(otp)
                .expiresAt(java.time.LocalDateTime.now().plusMinutes(10))
                .build();
        verificationCodeRepository.save(code);

        String message = "Your SecureTransfer password reset code is: " + otp + "\n\nThis code will expire in 10 minutes.";
        
        System.out.println("==================================================");
        System.out.println("DEVELOPMENT RESET OTP FOR " + email + ": " + otp);
        System.out.println("==================================================");
        
        emailService.sendGenericEmail(email, "SecureTransfer Password Reset", message);
    }

    public void registerUser(UserRegisterRequest registerRequest) {
        if (userRepository.existsByUsername(registerRequest.getUsername())) {
            throw new IllegalArgumentException("Username is already taken");
        }

        if (userRepository.existsByEmail(registerRequest.getEmail())) {
            throw new IllegalArgumentException("Email is already in use");
        }

        // Verify OTP
        com.securestorage.model.VerificationCode code = verificationCodeRepository
                .findByEmailAndCode(registerRequest.getEmail(), registerRequest.getOtpCode())
                .orElseThrow(() -> new IllegalArgumentException("Invalid OTP code"));

        if (code.getExpiresAt().isBefore(java.time.LocalDateTime.now())) {
            verificationCodeRepository.delete(code);
            throw new IllegalArgumentException("OTP code has expired");
        }

        // Delete OTP after successful verification
        verificationCodeRepository.delete(code);

        // Fetch or create default ROLE_USER
        Role userRole = roleRepository.findByName("ROLE_USER")
                .orElseGet(() -> {
                    Role role = Role.builder().name("ROLE_USER").build();
                    return roleRepository.save(role);
                });

        Set<Role> roles = new HashSet<>();
        roles.add(userRole);

        User user = User.builder()
                .username(registerRequest.getUsername())
                .email(registerRequest.getEmail())
                .passwordHash(passwordEncoder.encode(registerRequest.getPassword()))
                .roles(roles)
                .status("ACTIVE")
                .build();

        User savedUser = userRepository.save(user);
        keyManagementService.initializeUserKeys(savedUser);
        
        emailService.sendGenericEmail(savedUser.getEmail(), "Welcome to SecureTransfer", "Your account has been created successfully. Welcome!");
    }

    public void resetPassword(com.securestorage.dto.ResetPasswordRequest request) {
        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new IllegalArgumentException("No account found with that email address"));

        // Verify OTP
        com.securestorage.model.VerificationCode code = verificationCodeRepository
                .findByEmailAndCode(request.getEmail(), request.getOtpCode())
                .orElseThrow(() -> new IllegalArgumentException("Invalid OTP code"));

        if (code.getExpiresAt().isBefore(java.time.LocalDateTime.now())) {
            verificationCodeRepository.delete(code);
            throw new IllegalArgumentException("OTP code has expired");
        }

        // Update password and delete OTP
        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);
        verificationCodeRepository.delete(code);
        
        emailService.sendGenericEmail(user.getEmail(), "Password Reset Successful", "Your SecureTransfer password has been successfully reset. If you did not make this change, please contact support immediately.");
    }

    public TokenResponse refreshUserToken(RefreshTokenRequest refreshRequest) {
        String refreshToken = refreshRequest.getRefreshToken();
        if (jwtUtils.validateJwtToken(refreshToken)) {
            String username = jwtUtils.getUsernameFromJwtToken(refreshToken);
            UserDetails userDetails = userDetailsService.loadUserByUsername(username);
            
            String newAccessToken = jwtUtils.generateAccessToken(userDetails);
            String newRefreshToken = jwtUtils.generateRefreshToken(userDetails);

            List<String> roles = userDetails.getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority)
                    .collect(Collectors.toList());

            User user = userRepository.findByUsername(username)
                    .orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));

            return TokenResponse.builder()
                    .accessToken(newAccessToken)
                    .refreshToken(newRefreshToken)
                    .tokenType("Bearer")
                    .username(user.getUsername())
                    .email(user.getEmail())
                    .roles(roles)
                    .build();
        }
        throw new IllegalArgumentException("Invalid or expired refresh token");
    }
}
