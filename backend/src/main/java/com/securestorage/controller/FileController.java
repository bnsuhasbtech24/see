package com.securestorage.controller;

import com.securestorage.service.file.FileService;
import com.securestorage.dto.ApiResponse;
import com.securestorage.dto.FileResponse;
import com.securestorage.dto.FileDownloadResponse;
import com.securestorage.repository.FileRepository;
import com.securestorage.service.notification.EmailService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;

/**
 * Enterprise REST API Controller for zero-knowledge cryptographic file operations.
 * <p>
 * This controller manages the lifecycle of secure files in the system, including:
 * <ul>
 *   <li>Multipart encrypted file ingestion and version control updates</li>
 *   <li>Directory-scoped and global file retrieval and searching</li>
 *   <li>Secure download and inline stream previews with IP auditing</li>
 *   <li>Internal user-to-user sharing and time-limited/password-protected public link distribution</li>
 *   <li>Recycle bin soft-delete, restoration, and irreversible forensic purging</li>
 *   <li>Raw encrypted part retrieval for audit compliance and client-side inspection</li>
 * </ul>
 * </p>
 *
 * @author SecureStorage Engineering
 * @version 2.0.0 (Enterprise Refactor)
 * @since 1.0.0
 */
@RestController
@RequestMapping("/api/v1/files")
public class FileController {

    @Autowired
    private FileService fileService;
    
    @Autowired
    private EmailService emailService;
    
    @Autowired
    private FileRepository fileRepository;

    // =========================================================================
    // FILE INGESTION & UPLOAD ENDPOINTS
    // =========================================================================

    /**
     * Ingests a new encrypted file or creates a new version of an existing file.
     * <p>
     * Supports optional direct sharing upon upload, custom thumbnail cover images,
     * one-time burn-after-reading policies, and directory hierarchy assignment.
     * </p>
     *
     * @param receiverId       Optional UUID of the target recipient user for direct sharing.
     * @param file             The encrypted MultipartFile payload.
     * @param coverImage       Optional thumbnail cover image file.
     * @param burnAfterReading If true, the file will be automatically purged after first access.
     * @param parentFileId     Optional UUID of the parent file if creating a new version.
     * @param folderId         Optional UUID of the parent folder directory.
     * @param request          The HttpServletRequest to extract client IP telemetry.
     * @return A {@link ResponseEntity} containing an {@link ApiResponse} with the persisted {@link FileResponse}.
     */
    @PostMapping("/upload")
    public ResponseEntity<ApiResponse<FileResponse>> uploadFile(
            @RequestParam(value = "receiverId", required = false) String receiverId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "coverImage", required = false) MultipartFile coverImage,
            @RequestParam(value = "burnAfterReading", defaultValue = "false") boolean burnAfterReading,
            @RequestParam(value = "parentFileId", required = false) String parentFileId,
            @RequestParam(value = "folderId", required = false) String folderId,
            HttpServletRequest request) {
        
        String username = getCurrentUsername();
        FileResponse response = fileService.uploadFile(username, receiverId, file, coverImage, request.getRemoteAddr(), burnAfterReading, parentFileId, folderId);
        return ResponseEntity.ok(ApiResponse.success(response, "File uploaded and metadata saved successfully"));
    }

    // =========================================================================
    // RETRIEVAL & SEARCH ENDPOINTS
    // =========================================================================

    /**
     * Retrieves all active files owned by the authenticated user within a specific directory.
     *
     * @param folderId Optional UUID of the folder; if null or empty, returns root-level files.
     * @return A {@link ResponseEntity} containing a list of {@link FileResponse} objects.
     */
    @GetMapping("/my-files")
    public ResponseEntity<ApiResponse<List<FileResponse>>> getMyFiles(@RequestParam(required = false) String folderId) {
        String username = getCurrentUsername();
        List<FileResponse> files = fileService.getMyFiles(username, folderId);
        return ResponseEntity.ok(ApiResponse.success(files));
    }

    /**
     * Retrieves all files that have been securely shared with the authenticated user by third parties.
     *
     * @return A {@link ResponseEntity} containing a list of received {@link FileResponse} objects.
     */
    @GetMapping("/received")
    public ResponseEntity<ApiResponse<List<FileResponse>>> getReceivedFiles() {
        String username = getCurrentUsername();
        List<FileResponse> files = fileService.getReceivedFiles(username);
        return ResponseEntity.ok(ApiResponse.success(files));
    }

    /**
     * Searches active files owned by the authenticated user matching a substring query against original names.
     *
     * @param query The search keyword string.
     * @return A {@link ResponseEntity} containing matching {@link FileResponse} results.
     */
    @GetMapping("/search")
    public ResponseEntity<ApiResponse<List<FileResponse>>> searchMyFiles(@RequestParam("query") String query) {
        String username = getCurrentUsername();
        List<FileResponse> files = fileService.searchMyFiles(username, query);
        return ResponseEntity.ok(ApiResponse.success(files));
    }

    /**
     * Searches received shared files matching a substring query against original names.
     *
     * @param query The search keyword string.
     * @return A {@link ResponseEntity} containing matching received {@link FileResponse} results.
     */
    @GetMapping("/search-received")
    public ResponseEntity<ApiResponse<List<FileResponse>>> searchReceivedFiles(@RequestParam("query") String query) {
        String username = getCurrentUsername();
        List<FileResponse> files = fileService.searchReceivedFiles(username, query);
        return ResponseEntity.ok(ApiResponse.success(files));
    }

    /**
     * Retrieves the most recently accessed or modified files for the user's activity overview.
     *
     * @return A {@link ResponseEntity} containing a list of recent {@link FileResponse} objects.
     */
    @GetMapping("/recent")
    public ResponseEntity<ApiResponse<List<FileResponse>>> getRecentFiles() {
        String username = getCurrentUsername();
        List<FileResponse> files = fileService.getRecentFiles(username);
        return ResponseEntity.ok(ApiResponse.success(files));
    }

    /**
     * Retrieves all files marked as favorites/starred by the authenticated user.
     *
     * @return A {@link ResponseEntity} containing favorite {@link FileResponse} objects.
     */
    @GetMapping("/favorites")
    public ResponseEntity<ApiResponse<List<FileResponse>>> getFavoriteFiles() {
        String username = getCurrentUsername();
        List<FileResponse> files = fileService.getFavoriteFiles(username);
        return ResponseEntity.ok(ApiResponse.success(files));
    }

    /**
     * Retrieves the cryptographic version audit history for a specific file.
     *
     * @param id The UUID of the file.
     * @return A {@link ResponseEntity} containing the version history as a list of {@link FileResponse} objects.
     */
    @GetMapping("/{id}/history")
    public ResponseEntity<ApiResponse<List<FileResponse>>> getFileHistory(@PathVariable String id) {
        String username = getCurrentUsername();
        List<FileResponse> history = fileService.getFileHistory(id, username);
        return ResponseEntity.ok(ApiResponse.success(history));
    }

    // =========================================================================
    // DOWNLOAD & PREVIEW ENDPOINTS
    // =========================================================================

    /**
     * Downloads the decrypted binary content of a file, logging access IP telemetry and checking permissions.
     *
     * @param id      The UUID of the file to download.
     * @param request The HttpServletRequest for IP logging.
     * @return A byte array {@link ResponseEntity} with appropriate Content-Disposition and MIME headers.
     */
    @GetMapping("/{id}/download")
    public ResponseEntity<byte[]> downloadFile(
            @PathVariable String id,
            HttpServletRequest request) {
        String username = getCurrentUsername();
        String ipAddress = request.getRemoteAddr();
        FileDownloadResponse response = fileService.downloadFile(id, username, ipAddress);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + response.getOriginalName() + "\"")
                .header(HttpHeaders.CONTENT_TYPE, response.getMimeType())
                .body(response.getContent());
    }

    /**
     * Stream-previews a restricted shared file inline using an access password.
     *
     * @param shareId  The UUID of the share record.
     * @param password The access password provided by the share originator.
     * @param request  The HttpServletRequest for IP telemetry logging.
     * @return A byte array {@link ResponseEntity} formatted for inline browser rendering.
     */
    @PostMapping("/shares/{shareId}/preview")
    public ResponseEntity<byte[]> previewRestrictedShare(
            @PathVariable String shareId,
            @RequestParam("password") String password,
            HttpServletRequest request) {
        String username = getCurrentUsername();
        String ipAddress = request.getRemoteAddr();
        FileDownloadResponse response = fileService.previewRestrictedShare(shareId, username, password, ipAddress);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + response.getOriginalName() + "\"")
                .header(HttpHeaders.CONTENT_TYPE, response.getMimeType())
                .body(response.getContent());
    }

    /**
     * Downloads the raw encrypted parts archive (ZIP) for forensic auditing or manual offline decryption.
     *
     * @param id      The UUID of the file.
     * @param request The HttpServletRequest context.
     * @return A ZIP archive {@link Resource} containing raw ciphertext and key chunks.
     */
    @GetMapping("/{id}/download-raw")
    public ResponseEntity<Resource> downloadRawParts(@PathVariable String id, HttpServletRequest request) {
        String username = getCurrentUsername();
        Resource resource = fileService.downloadRawParts(id, username);
        
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/zip"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"raw_parts_" + id + ".zip\"")
                .body(resource);
    }

    // =========================================================================
    // METADATA MODIFICATION & LIFECYCLE ENDPOINTS
    // =========================================================================

    /**
     * Toggles the starred/favorite classification of a file.
     *
     * @param id The UUID of the file.
     * @return A success status message {@link ApiResponse}.
     */
    @PostMapping("/{id}/favorite")
    public ResponseEntity<ApiResponse<String>> toggleFavorite(@PathVariable String id) {
        String username = getCurrentUsername();
        fileService.toggleFavorite(id, username);
        return ResponseEntity.ok(ApiResponse.success("Favorite status toggled"));
    }

    /**
     * Renames a file while preserving its cryptographic history and version chain.
     *
     * @param id      The UUID of the file.
     * @param newName The new display name.
     * @return A success status message {@link ApiResponse}.
     */
    @PutMapping("/{id}/rename")
    public ResponseEntity<ApiResponse<String>> renameFile(
            @PathVariable String id,
            @RequestParam("newName") String newName) {
        String username = getCurrentUsername();
        fileService.renameFile(id, username, newName);
        return ResponseEntity.ok(ApiResponse.success("File renamed successfully"));
    }

    /**
     * Relocates a file to a new target directory hierarchy.
     *
     * @param id       The UUID of the file.
     * @param folderId The destination folder UUID; if null or empty, moves to root.
     * @return A success status message {@link ApiResponse}.
     */
    @PutMapping("/{id}/move")
    public ResponseEntity<ApiResponse<String>> moveFile(
            @PathVariable String id,
            @RequestParam(value = "folderId", required = false) String folderId) {
        String username = getCurrentUsername();
        fileService.moveFile(id, username, folderId);
        return ResponseEntity.ok(ApiResponse.success("File moved successfully"));
    }

    /**
     * Soft-deletes a file by sending it to the user's Recycle Bin.
     *
     * @param id The UUID of the file.
     * @return A success status message {@link ApiResponse}.
     */
    @PostMapping("/{id}/trash")
    public ResponseEntity<ApiResponse<String>> trashFile(@PathVariable String id) {
        String username = getCurrentUsername();
        fileService.trashFile(id, username);
        return ResponseEntity.ok(ApiResponse.success("File moved to trash"));
    }

    /**
     * Restores a soft-deleted file from the Recycle Bin back to active vault storage.
     *
     * @param id The UUID of the file.
     * @return A success status message {@link ApiResponse}.
     */
    @PostMapping("/{id}/restore")
    public ResponseEntity<ApiResponse<String>> restoreFile(@PathVariable String id) {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        fileService.restoreFile(id, username);
        return ResponseEntity.ok(ApiResponse.success("File restored successfully"));
    }

    /**
     * Permanently and irreversibly purges a file from storage and database.
     *
     * @param id The UUID of the file.
     * @return A success status message {@link ApiResponse}.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<String>> permanentlyDeleteFile(@PathVariable String id) {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        fileService.permanentlyDeleteFile(id, username);
        return ResponseEntity.ok(ApiResponse.success("File permanently deleted"));
    }

    /**
     * Retrieves all soft-deleted files currently residing in the user's Recycle Bin.
     *
     * @return A {@link ResponseEntity} containing trashed {@link FileResponse} objects.
     */
    @GetMapping("/trashed")
    public ResponseEntity<ApiResponse<List<FileResponse>>> getTrashedFiles() {
        String username = getCurrentUsername();
        List<FileResponse> files = fileService.getTrashedFiles(username);
        return ResponseEntity.ok(ApiResponse.success(files));
    }

    // =========================================================================
    // SHARING & PUBLIC DISTRIBUTION ENDPOINTS
    // =========================================================================

    /**
     * Shares a file internally with another registered enterprise vault user.
     *
     * @param id               The UUID of the file.
     * @param receiverUsername The username of the internal recipient.
     * @param burnAfterReading Whether the share should be purged after first view.
     * @param expiresInMinutes Optional time-to-live in minutes before expiration.
     * @param request          The HttpServletRequest for IP logging.
     * @return An {@link ApiResponse} containing the generated access password.
     */
    @PostMapping("/{id}/share")
    public ResponseEntity<ApiResponse<String>> shareFile(
            @PathVariable String id,
            @RequestParam("receiverUsername") String receiverUsername,
            @RequestParam(value = "burnAfterReading", defaultValue = "false") boolean burnAfterReading,
            @RequestParam(value = "expiresInMinutes", required = false) Integer expiresInMinutes,
            HttpServletRequest request) {
        String ownerUsername = getCurrentUsername();
        String rawPassword = fileService.shareFile(id, ownerUsername, receiverUsername, request.getRemoteAddr(), burnAfterReading, expiresInMinutes);
        return ResponseEntity.ok(ApiResponse.success(rawPassword, "File shared successfully"));
    }

    /**
     * Generates a password-protected external public link for anonymous file distribution.
     *
     * @param id               The UUID of the file.
     * @param password         The access password required for external downloads.
     * @param expiresInMinutes Optional expiration duration in minutes.
     * @return An {@link ApiResponse} containing the unique public link identifier.
     */
    @PostMapping("/{id}/public-link")
    public ResponseEntity<ApiResponse<String>> createPublicLink(
            @PathVariable String id,
            @RequestParam("password") String password,
            @RequestParam(value = "expiresInMinutes", required = false) Integer expiresInMinutes) {
        String username = getCurrentUsername();
        String linkId = fileService.createPublicLink(id, username, password, expiresInMinutes);
        return ResponseEntity.ok(ApiResponse.success(linkId, "Public link created"));
    }

    /**
     * Generates a password-protected public link and delivers it via automated email notification.
     *
     * @param id               The UUID of the file.
     * @param password         The access password required for download.
     * @param expiresInMinutes Optional expiration duration in minutes.
     * @param recipientEmail   The email address of the external recipient.
     * @param request          The HttpServletRequest to construct host-relative URLs.
     * @return An {@link ApiResponse} containing the public link ID.
     */
    @PostMapping("/{id}/public-link/email")
    public ResponseEntity<ApiResponse<String>> createAndEmailPublicLink(
            @PathVariable String id,
            @RequestParam("password") String password,
            @RequestParam(value = "expiresInMinutes", required = false) Integer expiresInMinutes,
            @RequestParam("recipientEmail") String recipientEmail,
            HttpServletRequest request) {
            
        String username = getCurrentUsername();
        
        // Generate the link
        String linkId = fileService.createPublicLink(id, username, password, expiresInMinutes);
        
        // Construct the full URL for the frontend public share page
        String scheme = request.getScheme();
        String serverName = request.getServerName();
        int frontendPort = "localhost".equals(serverName) ? 8000 : request.getServerPort(); 
        
        String linkUrl = String.format("%s://%s:%d/pages/public-share.html?linkId=%s", scheme, serverName, frontendPort, linkId);
        
        // Get the file to retrieve its name
        com.securestorage.model.File file = fileRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("File not found"));
        
        // Send the email notification
        emailService.sendSecureLinkEmail(recipientEmail, linkUrl, password, username, file.getOriginalName());
        
        return ResponseEntity.ok(ApiResponse.success(linkId, "Public link created and emailed successfully"));
    }

    /**
     * Downloads a file via an external public link upon valid password verification.
     *
     * @param linkId   The unique public link UUID.
     * @param password The required access password.
     * @return A downloadable {@link Resource} payload.
     */
    @PostMapping("/public/{linkId}/download")
    public ResponseEntity<Resource> downloadPublicLink(
            @PathVariable String linkId,
            @RequestParam("password") String password) {
        
        FileDownloadResponse downloadResponse = fileService.downloadPublicLink(linkId, password);
        ByteArrayResource resource = new ByteArrayResource(downloadResponse.getContent());
        
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + downloadResponse.getOriginalName() + "\"")
                .contentType(MediaType.parseMediaType(downloadResponse.getMimeType()))
                .contentLength(downloadResponse.getContent().length)
                .body(resource);
    }

    /**
     * Accepts an incoming shared file transmission into the recipient's active workspace.
     *
     * @param shareId  The UUID of the share record.
     * @param password The access password provided by the sender.
     * @return A success status message {@link ApiResponse}.
     */
    @PostMapping("/shares/{shareId}/accept")
    public ResponseEntity<ApiResponse<String>> acceptShare(
            @PathVariable String shareId,
            @RequestParam("password") String password) {
        String username = getCurrentUsername();
        fileService.acceptShare(shareId, username, password);
        return ResponseEntity.ok(ApiResponse.success("Share accepted successfully"));
    }
    
    /**
     * Saves a copy of a shared file permanently into the recipient user's personal vault.
     *
     * @param shareId  The UUID of the share record.
     * @param password The access password provided by the sender.
     * @return An {@link ApiResponse} containing the newly created {@link FileResponse} in the recipient's vault.
     */
    @PostMapping("/shares/{shareId}/save")
    public ResponseEntity<ApiResponse<FileResponse>> saveShareToVault(
            @PathVariable String shareId,
            @RequestParam("password") String password) {
        String username = getCurrentUsername();
        FileResponse savedFile = fileService.saveToVault(shareId, username, password);
        return ResponseEntity.ok(ApiResponse.success(savedFile, "File saved to your vault successfully"));
    }

    /**
     * Rejects an incoming shared file transmission.
     *
     * @param shareId The UUID of the share record.
     * @return A success status message {@link ApiResponse}.
     */
    @PostMapping("/shares/{shareId}/reject")
    public ResponseEntity<ApiResponse<String>> rejectShare(@PathVariable String shareId) {
        String username = getCurrentUsername();
        fileService.rejectShare(shareId, username);
        return ResponseEntity.ok(ApiResponse.success("Share rejected successfully"));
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
