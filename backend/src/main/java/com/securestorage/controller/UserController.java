package com.securestorage.controller;

import com.securestorage.service.user.UserService;
import com.securestorage.dto.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

/**
 * Enterprise REST API Controller for User Account Management and Security Audit Telemetry.
 * <p>
 * This controller provides authenticated endpoints for managing user profile attributes,
 * monitoring storage quota consumption, reviewing cryptographic authentication history,
 * querying user activity logs, and listing enterprise directory members for file collaboration.
 * </p>
 *
 * @author SecureStorage Engineering
 * @version 2.0.0 (Enterprise Refactor)
 * @since 1.0.0
 */
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    @Autowired
    private UserService userService;

    // =========================================================================
    // USER PROFILE & ACCOUNT SETTINGS
    // =========================================================================

    /**
     * Retrieves the profile metadata, storage quota telemetry, and security settings of the authenticated user.
     *
     * @return A {@link ResponseEntity} containing an {@link ApiResponse} with the {@link UserProfileResponse}.
     */
    @GetMapping("/me")
    public ResponseEntity<ApiResponse<UserProfileResponse>> getUserProfile() {
        String username = getCurrentUsername();
        UserProfileResponse profile = userService.getUserProfile(username);
        return ResponseEntity.ok(ApiResponse.success(profile));
    }

    /**
     * Updates the authenticated user's account password with old password verification and IP auditing.
     *
     * @param request        The validated request payload containing the current password and new password.
     * @param servletRequest The HttpServletRequest to capture client IP address for security auditing.
     * @return A {@link ResponseEntity} containing a success status message {@link ApiResponse}.
     */
    @PutMapping("/me/password")
    public ResponseEntity<ApiResponse<String>> updatePassword(
            @Valid @RequestBody UpdatePasswordRequest request,
            HttpServletRequest servletRequest) {
        String username = getCurrentUsername();
        userService.updatePassword(username, request, servletRequest.getRemoteAddr());
        return ResponseEntity.ok(ApiResponse.success("Password updated successfully"));
    }

    // =========================================================================
    // SECURITY AUDIT & ACTIVITY TELEMETRY
    // =========================================================================

    /**
     * Retrieves a paginated history of authentication attempts, logins, and IP tracking records for the user.
     *
     * @param page The zero-indexed page number (default: 0).
     * @param size The number of records per page (default: 10).
     * @return A paginated {@link ResponseEntity} containing {@link LoginHistoryResponse} records.
     */
    @GetMapping("/me/login-history")
    public ResponseEntity<ApiResponse<Page<LoginHistoryResponse>>> getLoginHistory(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        String username = getCurrentUsername();
        Pageable pageable = PageRequest.of(page, size);
        Page<LoginHistoryResponse> history = userService.getLoginHistory(username, pageable);
        return ResponseEntity.ok(ApiResponse.success(history));
    }

    /**
     * Retrieves a paginated audit log of cryptographic file operations and vault modifications performed by the user.
     *
     * @param page The zero-indexed page number (default: 0).
     * @param size The number of records per page (default: 10).
     * @return A paginated {@link ResponseEntity} containing {@link AuditLogResponse} records.
     */
    @GetMapping("/me/activity")
    public ResponseEntity<ApiResponse<Page<AuditLogResponse>>> getActivityLog(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        String username = getCurrentUsername();
        Pageable pageable = PageRequest.of(page, size);
        Page<AuditLogResponse> logs = userService.getActivityLog(username, pageable);
        return ResponseEntity.ok(ApiResponse.success(logs));
    }

    // =========================================================================
    // DIRECTORY COLLABORATION ENDPOINTS
    // =========================================================================

    /**
     * Retrieves a directory list of registered enterprise users to facilitate file sharing and collaboration.
     *
     * @return A {@link ResponseEntity} containing a list of {@link UserDTO} objects.
     */
    @GetMapping
    public ResponseEntity<ApiResponse<java.util.List<UserDTO>>> getAllUsers() {
        java.util.List<UserDTO> users = userService.getAllUsers();
        return ResponseEntity.ok(ApiResponse.success(users));
    }

    // =========================================================================
    // PRIVATE UTILITY METHODS
    // =========================================================================

    /**
     * Helper method to extract the authenticated username from Spring Security context.
     *
     * @return The authenticated username string.
     */
    private String getCurrentUsername() {
        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (principal instanceof UserDetails) {
            return ((UserDetails) principal).getUsername();
        }
        return principal.toString();
    }
}
