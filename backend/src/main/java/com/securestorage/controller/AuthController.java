package com.securestorage.controller;

import com.securestorage.service.auth.AuthService;
import com.securestorage.dto.ApiResponse;
import com.securestorage.dto.RefreshTokenRequest;
import com.securestorage.dto.TokenResponse;
import com.securestorage.dto.UserLoginRequest;
import com.securestorage.dto.UserRegisterRequest;
import com.securestorage.dto.ResetPasswordRequest;
import com.securestorage.dto.SendOtpRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

/**
 * Enterprise REST API Controller for Identity, Authentication, and Access Management.
 * <p>
 * This controller orchestrates user identity workflows and security handshakes, including:
 * <ul>
 *   <li>One-Time Password (OTP) verification and email delivery for registration and recovery</li>
 *   <li>User account enrollment and zero-knowledge cryptographic credential bootstrapping</li>
 *   <li>JWT session creation, IP telemetry validation, and token refresh exchange</li>
 *   <li>Time-based One-Time Password (TOTP) Multi-Factor Authentication (MFA) setup and login verification</li>
 * </ul>
 * </p>
 *
 * @author SecureStorage Engineering
 * @version 2.0.0 (Enterprise Refactor)
 * @since 1.0.0
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    @Autowired
    private AuthService authService;

    // =========================================================================
    // OTP & PASSWORD RECOVERY ENDPOINTS
    // =========================================================================

    /**
     * Triggers delivery of a registration verification OTP to the user's email address.
     *
     * @param request The OTP request containing the target email address.
     * @return A {@link ResponseEntity} containing a success status {@link ApiResponse}.
     */
    @PostMapping("/send-otp")
    public ResponseEntity<ApiResponse<String>> sendOtp(@Valid @RequestBody SendOtpRequest request) {
        authService.sendOtp(request.getEmail());
        return ResponseEntity.ok(ApiResponse.success("OTP sent successfully to " + request.getEmail()));
    }

    /**
     * Triggers delivery of a password recovery OTP to an existing user's registered email address.
     *
     * @param request The OTP request containing the target email address.
     * @return A {@link ResponseEntity} containing a success status {@link ApiResponse}.
     */
    @PostMapping("/forgot-password/send-otp")
    public ResponseEntity<ApiResponse<String>> sendForgotPasswordOtp(@Valid @RequestBody SendOtpRequest request) {
        authService.sendForgotPasswordOtp(request.getEmail());
        return ResponseEntity.ok(ApiResponse.success("Password reset OTP sent successfully to " + request.getEmail()));
    }

    /**
     * Resets a user's account password upon successful verification of the recovery OTP.
     *
     * @param request The password reset payload containing email, OTP code, and new password.
     * @return A {@link ResponseEntity} containing a success status {@link ApiResponse}.
     */
    @PostMapping("/forgot-password/reset")
    public ResponseEntity<ApiResponse<String>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
        return ResponseEntity.ok(ApiResponse.success("Password reset successfully!"));
    }

    // =========================================================================
    // REGISTRATION & LOGIN ENDPOINTS
    // =========================================================================

    /**
     * Registers a new enterprise user account with initial storage quota and security roles.
     *
     * @param signUpRequest The validated user registration payload.
     * @return A {@link ResponseEntity} containing a success status {@link ApiResponse}.
     */
    @PostMapping("/register")
    public ResponseEntity<ApiResponse<String>> registerUser(@Valid @RequestBody UserRegisterRequest signUpRequest) {
        authService.registerUser(signUpRequest);
        return ResponseEntity.ok(ApiResponse.success("User registered successfully!"));
    }

    /**
     * Authenticates user credentials and issues JWT session tokens (or Pre-Auth MFA token).
     *
     * @param loginRequest The user login credentials (email/username and password).
     * @param request      The HttpServletRequest to capture client IP telemetry.
     * @return A {@link ResponseEntity} containing the JWT {@link TokenResponse} or MFA challenge.
     */
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<TokenResponse>> authenticateUser(
            @Valid @RequestBody UserLoginRequest loginRequest,
            HttpServletRequest request) {
        TokenResponse tokenResponse = authService.authenticateUser(loginRequest, request.getRemoteAddr());
        return ResponseEntity.ok(ApiResponse.success(tokenResponse, "User authenticated successfully!"));
    }

    /**
     * Exchanges a valid refresh token for a newly issued access token.
     *
     * @param refreshRequest The request containing the refresh token string.
     * @return A {@link ResponseEntity} containing the renewed JWT {@link TokenResponse}.
     */
    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<TokenResponse>> refreshUserToken(@Valid @RequestBody RefreshTokenRequest refreshRequest) {
        TokenResponse tokenResponse = authService.refreshUserToken(refreshRequest);
        return ResponseEntity.ok(ApiResponse.success(tokenResponse, "Token refreshed successfully!"));
    }

    // =========================================================================
    // MULTI-FACTOR AUTHENTICATION (MFA / 2FA) ENDPOINTS
    // =========================================================================

    /**
     * Verifies a 6-digit TOTP MFA code during the login challenge and issues the final access token.
     *
     * @param request     A map containing the username and the 6-digit TOTP verification code.
     * @param httpRequest The HttpServletRequest for IP logging.
     * @return A {@link ResponseEntity} containing the authenticated JWT {@link TokenResponse}.
     */
    @PostMapping("/login/verify-mfa")
    public ResponseEntity<ApiResponse<TokenResponse>> verifyMfaLogin(
            @RequestBody Map<String, String> request,
            HttpServletRequest httpRequest) {
        // Here we extract the "username" (subject) from the PreAuth token in frontend
        // and send it along with the code. Or we could extract it from the PreAuth token in the request header.
        // Assuming frontend sends { "username": "...", "code": "..." }
        String username = request.get("username");
        String code = request.get("code");
        TokenResponse tokenResponse = authService.verifyMfaLogin(username, code, httpRequest.getRemoteAddr());
        return ResponseEntity.ok(ApiResponse.success(tokenResponse, "MFA verified successfully!"));
    }

    /**
     * Initiates TOTP 2FA enrollment for an authenticated user, returning the secret key and QR code image URI.
     *
     * @param authentication The Spring Security authentication context of the active user.
     * @return A {@link ResponseEntity} containing the TOTP secret and Base64 QR code image data.
     */
    @PostMapping("/2fa/setup")
    public ResponseEntity<ApiResponse<Map<String, String>>> setup2fa(Authentication authentication) {
        Map<String, String> qrData = authService.setup2fa(authentication);
        return ResponseEntity.ok(ApiResponse.success(qrData, "QR code generated successfully"));
    }

    /**
     * Verifies and permanently enables TOTP 2FA on the user's account upon confirming a valid enrollment code.
     *
     * @param authentication The Spring Security authentication context of the active user.
     * @param request        A map containing the 6-digit TOTP verification code.
     * @return A {@link ResponseEntity} containing a success status {@link ApiResponse}.
     */
    @PostMapping("/2fa/enable")
    public ResponseEntity<ApiResponse<String>> enable2fa(
            Authentication authentication,
            @RequestBody Map<String, String> request) {
        authService.enable2fa(authentication, request.get("code"));
        return ResponseEntity.ok(ApiResponse.success("2FA enabled successfully"));
    }
}
