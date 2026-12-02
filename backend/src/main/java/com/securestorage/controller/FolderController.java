package com.securestorage.controller;

import com.securestorage.model.Folder;
import com.securestorage.service.file.FolderService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Enterprise REST API Controller for Hierarchical Directory and Folder Management.
 * <p>
 * This controller manages folder directory trees within the user's encrypted vault, including:
 * <ul>
 *   <li>Directory traversal and scoped child folder listing</li>
 *   <li>Recursive folder hierarchy creation and structural arrangement</li>
 *   <li>Directory renaming and cross-folder relocation</li>
 *   <li>Secure directory deletion and cleanup</li>
 * </ul>
 * </p>
 *
 * @author SecureStorage Engineering
 * @version 2.0.0 (Enterprise Refactor)
 * @since 1.0.0
 */
@RestController
@RequestMapping("/api/v1/folders")
@RequiredArgsConstructor
public class FolderController {

    private final FolderService folderService;

    // =========================================================================
    // DIRECTORY RETRIEVAL & TRAVERSAL ENDPOINTS
    // =========================================================================

    /**
     * Retrieves all immediate child folders for a given parent directory or root vault.
     *
     * @param authentication The Spring Security authentication token of the current user.
     * @param parentId       Optional UUID of the parent folder; if null or empty, lists root folders.
     * @return A {@link ResponseEntity} containing the matching list of {@link Folder} entities.
     */
    @GetMapping
    public ResponseEntity<List<Folder>> getFolders(Authentication authentication,
                                                   @RequestParam(required = false) String parentId) {
        String userId = authentication.getName(); // assuming subject is user ID
        List<Folder> folders = folderService.getFolders(userId, parentId);
        return ResponseEntity.ok(folders);
    }

    /**
     * Retrieves the entire folder directory hierarchy for the authenticated user across all levels.
     *
     * @param authentication The Spring Security authentication token of the current user.
     * @return A {@link ResponseEntity} containing a flattened list of all user {@link Folder} entities.
     */
    @GetMapping("/all")
    public ResponseEntity<List<Folder>> getAllFolders(Authentication authentication) {
        String userId = authentication.getName();
        List<Folder> folders = folderService.getAllFolders(userId);
        return ResponseEntity.ok(folders);
    }

    // =========================================================================
    // DIRECTORY CREATION & MODIFICATION ENDPOINTS
    // =========================================================================

    /**
     * Creates a new folder directory within the user's encrypted vault.
     *
     * @param authentication The Spring Security authentication token.
     * @param request        A map containing the folder 'name' and optional 'parentId'.
     * @return A {@link ResponseEntity} containing the newly persisted {@link Folder} entity.
     */
    @PostMapping
    public ResponseEntity<Folder> createFolder(Authentication authentication,
                                               @RequestBody Map<String, String> request) {
        String userId = authentication.getName();
        String name = request.get("name");
        String parentId = request.get("parentId");
        Folder folder = folderService.createFolder(userId, name, parentId);
        return ResponseEntity.ok(folder);
    }

    /**
     * Renames an existing directory while preserving its contents and structural relationships.
     *
     * @param authentication The Spring Security authentication token.
     * @param id             The UUID of the target folder.
     * @param newName        The new name to assign to the folder.
     * @return A {@link ResponseEntity} containing the updated {@link Folder} entity.
     */
    @PutMapping("/{id}/rename")
    public ResponseEntity<Folder> renameFolder(Authentication authentication,
                                               @PathVariable String id,
                                               @RequestParam("newName") String newName) {
        String userId = authentication.getName();
        Folder folder = folderService.renameFolder(id, userId, newName);
        return ResponseEntity.ok(folder);
    }

    /**
     * Relocates an existing folder directory to a new parent folder in the hierarchy.
     *
     * @param authentication The Spring Security authentication token.
     * @param id             The UUID of the target folder.
     * @param parentId       The UUID of the destination parent folder (null or empty for root).
     * @return A {@link ResponseEntity} containing the updated {@link Folder} entity.
     */
    @PutMapping("/{id}/move")
    public ResponseEntity<Folder> moveFolder(Authentication authentication,
                                             @PathVariable String id,
                                             @RequestParam(value = "parentId", required = false) String parentId) {
        String userId = authentication.getName();
        Folder folder = folderService.moveFolder(id, userId, parentId);
        return ResponseEntity.ok(folder);
    }

    // =========================================================================
    // DIRECTORY DELETION & LIFECYCLE ENDPOINTS
    // =========================================================================

    /**
     * Deletes a folder directory and manages child item lifecycle according to retention rules.
     *
     * @param authentication The Spring Security authentication token.
     * @param id             The UUID of the folder to delete.
     * @return An empty HTTP 200 OK {@link ResponseEntity}.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteFolder(Authentication authentication, @PathVariable String id) {
        String userId = authentication.getName();
        folderService.deleteFolder(id, userId);
        return ResponseEntity.ok().build();
    }
}
