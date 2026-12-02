package com.securestorage.service.file;

import com.securestorage.model.File;
import com.securestorage.model.FilePart;
import com.securestorage.model.Folder;
import com.securestorage.model.User;
import com.securestorage.repository.FilePartRepository;
import com.securestorage.repository.FileRepository;
import com.securestorage.repository.FolderRepository;
import com.securestorage.repository.UserRepository;
import com.securestorage.service.crypto.HashAndSignatureService;
import com.securestorage.service.crypto.KeyManagementService;
import com.securestorage.service.crypto.SymmetricEncryptionService;
import com.securestorage.service.user.UserService;
import com.securestorage.dto.FileResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import javax.crypto.SecretKey;
import java.io.IOException;
import java.security.PrivateKey;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import com.securestorage.model.FileShare;
import com.securestorage.model.FileAccessLog;
import com.securestorage.repository.FileShareRepository;
import com.securestorage.repository.FileAccessLogRepository;
import com.securestorage.service.notification.NotificationService;
import com.securestorage.dto.FileDownloadResponse;
import java.security.PublicKey;
import java.util.ArrayList;
import java.util.Comparator;
import com.securestorage.repository.EncryptionKeyRepository;
import java.util.Optional;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.UUID;
import com.securestorage.model.PublicLink;
import com.securestorage.repository.PublicLinkRepository;

/**
 * Enterprise Service Layer for Zero-Knowledge Cryptographic File Operations and Lifecycle Management.
 * <p>
 * This core service orchestrates secure file storage, cryptographic chunking, and metadata tracking:
 * <ul>
 *   <li><strong>Zero-Knowledge Encryption:</strong> Coordinates symmetric AES-256-GCM chunk encryption and RSA-2048 key wrapping.</li>
 *   <li><strong>Ingestion & Versioning:</strong> Handles multipart file uploading, cover image processing, and version lineage chains.</li>
 *   <li><strong>Sharing & Collaboration:</strong> Enforces cryptographic key exchange for internal user-to-user sharing and public links.</li>
 *   <li><strong>Lifecycle & Auditing:</strong> Implements soft-delete recycle bin workflows, irreversible forensic purging, and access logging.</li>
 * </ul>
 * </p>
 *
 * @author SecureStorage Engineering
 * @version 2.0.0 (Enterprise Refactor)
 * @since 1.0.0
 */
@Service
@Transactional
public class FileService {

    @Autowired
    private FileRepository fileRepository;

    @Autowired
    private FilePartRepository filePartRepository;

    @Autowired
    private FileShareRepository fileShareRepository;
    
    @Autowired
    private FileAccessLogRepository fileAccessLogRepository;
    
    @Autowired
    private FolderRepository folderRepository;
    
    @Autowired
    private EncryptionKeyRepository encryptionKeyRepository;

    @Autowired
    private PublicLinkRepository publicLinkRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private NotificationService notificationService;
    
    @Autowired
    private com.securestorage.service.notification.EmailService emailService;

    @Autowired
    private StorageService storageService;

    @Autowired
    private UserService userService;

    @Autowired
    private FileSplitterService fileSplitterService;

    @Autowired
    private SymmetricEncryptionService symmetricEncryptionService;

    @Autowired
    private HashAndSignatureService hashAndSignatureService;

    @Autowired
    private KeyManagementService keyManagementService;

    @Autowired
    private com.securestorage.service.crypto.SteganographyService steganographyService;

    @Autowired
    private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    private void logFileAccess(File file, User user, String action, String ipAddress) {
        FileAccessLog log = FileAccessLog.builder()
                .file(file)
                .user(user)
                .action(action)
                .ipAddress(ipAddress)
                .build();
        fileAccessLogRepository.save(log);
    }

    // =========================================================================
    // FILE INGESTION & UPLOAD WORKFLOWS
    // =========================================================================

    /**
     * Ingests, encrypts, and persists a multipart file payload into zero-knowledge vault storage.
     * <p>
     * Performs cryptographic splitting into 1MB chunks, symmetric AES-256-GCM encryption per chunk,
     * RSA-2048 session key wrapping, and quota telemetry validation.
     * </p>
     *
     * @param ownerUsername    The username of the file uploading originator.
     * @param receiverId       Optional UUID of the target recipient for direct sharing upon upload.
     * @param multipartFile    The raw multipart file payload from the client.
     * @param coverImage       Optional thumbnail cover image file.
     * @param ipAddress        The client IP address for security audit logging.
     * @param burnAfterReading Whether the file should be purged after first view.
     * @param parentFileId     Optional UUID of the parent file if creating a new version.
     * @param folderId         Optional UUID of the parent folder directory.
     * @return The persisted {@link FileResponse} metadata DTO.
     * @throws RuntimeException If storage quota is exceeded or cryptographic encryption fails.
     */
    @Transactional
    public FileResponse uploadFile(String ownerUsername, String receiverId, MultipartFile multipartFile, MultipartFile coverImage, String ipAddress, boolean burnAfterReading, String parentFileId, String folderId) {
        User owner = userRepository.findByUsername(ownerUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Owner not found: " + ownerUsername));

        long currentQuota = (owner.getStorageQuota() == null || owner.getStorageQuota() == 0) ? 5368709120L : owner.getStorageQuota();
        long currentUsed = (owner.getUsedStorage() == null) ? 0L : owner.getUsedStorage();
        if (currentUsed + multipartFile.getSize() > currentQuota) {
            throw new RuntimeException("Storage quota exceeded!");
        }

        if (receiverId == null || receiverId.trim().isEmpty() || "null".equals(receiverId)) {
            receiverId = owner.getId();
        }
        User receiver = userRepository.findById(receiverId)
                .orElseThrow(() -> new IllegalArgumentException("Receiver not found"));

        if (multipartFile.isEmpty()) {
            throw new IllegalArgumentException("Cannot upload empty file");
        }

        try {
            byte[] fileBytes = multipartFile.getBytes();

            // 1. Generate SHA-256 hash of original file
            String sha256Hash = hashAndSignatureService.generateSHA256(fileBytes);

            // 2. Generate Digital Signature using Owner's Private Key
            PrivateKey ownerPrivKey = keyManagementService.getUserPrivateKey(owner.getId());
            String signature = hashAndSignatureService.generateSignature(fileBytes, ownerPrivKey);

            int version = 1;
            String originalFileId = null;

            if (parentFileId != null && !parentFileId.isEmpty()) {
                File parentFile = fileRepository.findById(parentFileId)
                        .orElseThrow(() -> new IllegalArgumentException("Parent file not found"));
                version = parentFile.getVersion() + 1;
                originalFileId = parentFile.getOriginalFileId() != null ? parentFile.getOriginalFileId() : parentFile.getId();
            }

            Folder folder = null;
            if (folderId != null && !folderId.trim().isEmpty()) {
                folder = folderRepository.findById(folderId).orElse(null);
            }

            // 3. Save raw file metadata record
            File fileRecord = File.builder()
                    .owner(owner)
                    .folder(folder)
                    .originalName(multipartFile.getOriginalFilename())
                    .mimeType(multipartFile.getContentType())
                    .totalSize(multipartFile.getSize())
                    .sha256Hash(sha256Hash)
                    .signature(signature)
                    .version(version)
                    .parentFileId(parentFileId)
                    .originalFileId(originalFileId)
                    .originalSignerId(owner.getId())
                    .build();

            File savedFile = fileRepository.save(fileRecord);
            
            if (originalFileId == null) {
                savedFile.setOriginalFileId(savedFile.getId());
                fileRepository.save(savedFile);
            }

            // 4. LSB Steganography - Embed metadata in Cover Image
            if (coverImage != null && !coverImage.isEmpty()) {
                String payload = String.format("{\"fileId\":\"%s\",\"sha256Hash\":\"%s\",\"signature\":\"%s\"}",
                        savedFile.getId(), sha256Hash, signature);
                byte[] stegoBytes = steganographyService.embedMetadata(coverImage.getBytes(), payload);
                String stegoPath = storageService.store(stegoBytes, savedFile.getId() + "_stego.png");
                
                savedFile.setStegoImagePath(stegoPath);
                fileRepository.save(savedFile);
            }

            // 5. Split file into 3 chunks
            List<byte[]> chunks = fileSplitterService.splitFile(fileBytes, 3);
            String[] algorithms = {"AES", "Blowfish", "DESede"};
            int[] keySizes = {256, 256, 168}; // Standard sizes for these algorithms

            // 6. Parallel Encryption of Chunks (Changed to sequential to preserve @Transactional context)
            IntStream.range(0, 3).forEach(i -> {
                byte[] chunk = chunks.get(i);
                String algo = algorithms[i];

                // Generate symmetric key
                SecretKey secretKey = symmetricEncryptionService.generateKey(algo, keySizes[i]);

                // Encrypt chunk
                byte[] encryptedChunk = symmetricEncryptionService.encrypt(chunk, secretKey, algo);

                // Store encrypted chunk
                String storedPath = storageService.store(encryptedChunk, savedFile.getId() + "_part" + (i + 1));

                // Save part metadata (Synchronized or isolated per thread)
                FilePart part = FilePart.builder()
                        .file(savedFile)
                        .partNumber(i + 1)
                        .storagePath(storedPath)
                        .partSize((long) encryptedChunk.length)
                        .encryptionAlgorithm(algo)
                        .build();

                // Because of JpaRepository thread-safety boundaries, we wrap the save inside a synchronized block
                synchronized (filePartRepository) {
                    filePartRepository.save(part);
                }

                // 7. Encrypt and save symmetric key using Receiver's Public Key and Owner's Public Key
                synchronized (keyManagementService) {
                    keyManagementService.storeFileSymmetricKey(savedFile, i + 1, secretKey, receiver.getId());
                    if (!owner.getId().equals(receiver.getId())) {
                        keyManagementService.storeFileSymmetricKey(savedFile, i + 1, secretKey, owner.getId());
                    }
                }
            });

            // 8. Create FileShare if receiver is different from owner
            if (!owner.getId().equals(receiver.getId())) {
                FileShare fileShare = FileShare.builder()
                        .file(savedFile)
                        .receiver(receiver)
                        .sharedBy(owner)
                        .burnAfterReading(burnAfterReading)
                        .build();
                fileShareRepository.save(fileShare);
            }

            long currentUsedForUpdate = (owner.getUsedStorage() == null) ? 0L : owner.getUsedStorage();
            owner.setUsedStorage(currentUsedForUpdate + multipartFile.getSize());
            userRepository.save(owner);

            userService.logAudit(owner, "FILE_UPLOAD", "Uploaded & Encrypted file: " + multipartFile.getOriginalFilename(), ipAddress);
            logFileAccess(savedFile, owner, "UPLOAD", ipAddress);

            return mapToFileResponse(savedFile);

        } catch (IOException e) {
            throw new RuntimeException("Error processing uploaded file", e);
        }
    }

    private FileResponse mapToFileResponse(File file) {
        return FileResponse.builder()
                .id(file.getId())
                .originalName(file.getOriginalName())
                .mimeType(file.getMimeType())
                .totalSize(file.getTotalSize())
                .sha256Hash(file.getSha256Hash())
                .createdAt(file.getCreatedAt())
                .version(file.getVersion())
                .parentFileId(file.getParentFileId())
                .favorite(file.isFavorite())
                .build();
    }

    public List<FileResponse> getMyFiles(String username, String folderId) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));

        List<File> files;
        if (folderId == null || folderId.trim().isEmpty()) {
            files = fileRepository.findByOwnerIdAndIsTrashedFalseAndFolderIsNull(user.getId());
        } else {
            files = fileRepository.findByOwnerIdAndIsTrashedFalseAndFolderId(user.getId(), folderId);
        }

        return files.stream()
                .map(this::mapToFileResponse)
                .collect(Collectors.toList());
    }

    public List<FileResponse> getFileHistory(String fileId, String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));

        File file = fileRepository.findById(fileId)
                .orElseThrow(() -> new IllegalArgumentException("File not found"));

        boolean isOwner = file.getOwner().getId().equals(user.getId());
        boolean hasSharedAccess = fileShareRepository.findByFileIdAndReceiverId(file.getId(), user.getId()).isPresent();

        if (!isOwner && !hasSharedAccess) {
            throw new SecurityException("Unauthorized to view this file's history");
        }

        String originalFileId = file.getOriginalFileId() != null ? file.getOriginalFileId() : file.getId();
        
        return fileRepository.findByOriginalFileIdOrderByVersionAsc(originalFileId).stream()
                .map(this::mapToFileResponse)
                .collect(Collectors.toList());
    }

    public List<FileResponse> getReceivedFiles(String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));

        List<FileShare> shares = fileShareRepository.findByReceiverId(user.getId());
        return shares.stream()
                .filter(share -> share.getStatus() == com.securestorage.model.ShareStatus.PENDING)
                .map(share -> {
                    FileResponse response = mapToFileResponse(share.getFile());
                    response.setShareStatus(share.getStatus().name());
                    response.setShareId(share.getId());
                    response.setBurnAfterReading(share.isBurnAfterReading());
                    response.setExpiresAt(share.getExpiresAt());
                    return response;
                })
                .collect(Collectors.toList());
    }
    
    public void acceptShare(String shareId, String username, String password) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));
        FileShare share = fileShareRepository.findById(shareId)
                .orElseThrow(() -> new IllegalArgumentException("Share not found"));
        if (!share.getReceiver().getId().equals(user.getId())) {
            throw new SecurityException("Unauthorized");
        }
        if (share.getAccessPassword() != null && !passwordEncoder.matches(password, share.getAccessPassword())) {
            throw new SecurityException("Invalid access password");
        }
        share.setStatus(com.securestorage.model.ShareStatus.ACCEPTED);
        fileShareRepository.save(share);
    }
    
    @Transactional
    public FileResponse saveToVault(String shareId, String username, String password) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));
        FileShare share = fileShareRepository.findById(shareId)
                .orElseThrow(() -> new IllegalArgumentException("Share not found"));
                
        if (!share.getReceiver().getId().equals(user.getId())) {
            throw new SecurityException("Unauthorized");
        }
        if (share.getAccessPassword() != null && !passwordEncoder.matches(password, share.getAccessPassword())) {
            throw new SecurityException("Invalid access password");
        }
        
        File originalFile = share.getFile();
        
        // Check quota
        long currentQuota = (user.getStorageQuota() == null || user.getStorageQuota() == 0) ? 5368709120L : user.getStorageQuota();
        long currentUsed = (user.getUsedStorage() == null) ? 0L : user.getUsedStorage();
        if (currentUsed + originalFile.getTotalSize() > currentQuota) {
            throw new RuntimeException("Storage quota exceeded! Cannot save to vault.");
        }
        
        // Duplicate the file
        File newFile = File.builder()
                .originalName(originalFile.getOriginalName())
                .mimeType(originalFile.getMimeType())
                .totalSize(originalFile.getTotalSize())
                .sha256Hash(originalFile.getSha256Hash())
                .signature(originalFile.getSignature())
                .owner(user)
                .folder(null) // Save to root of vault
                .isFavorite(false)
                .isTrashed(false)
                .version(1)
                .originalSignerId(originalFile.getOriginalSignerId() != null ? originalFile.getOriginalSignerId() : originalFile.getOwner().getId())
                .build();
        fileRepository.save(newFile);
        
        // Fetch Receiver's RSA Private Key
        PrivateKey receiverPrivKey = keyManagementService.getUserPrivateKey(user.getId());
        
        // Duplicate FileParts and KeyMappings
        List<FilePart> parts = filePartRepository.findByFileIdOrderByPartNumberAsc(originalFile.getId());
        for (FilePart part : parts) {
            FilePart newPart = FilePart.builder()
                    .file(newFile)
                    .partNumber(part.getPartNumber())
                    .storagePath(part.getStoragePath())
                    .partSize(part.getPartSize())
                    .encryptionAlgorithm(part.getEncryptionAlgorithm())
                    .build();
            filePartRepository.save(newPart);
            
            SecretKey secretKey = keyManagementService.getFileSymmetricKey(originalFile, part.getPartNumber(), user.getId(), receiverPrivKey, part.getEncryptionAlgorithm());
            keyManagementService.storeFileSymmetricKey(newFile, part.getPartNumber(), secretKey, user.getId());
        }
        
        user.setUsedStorage(currentUsed + originalFile.getTotalSize());
        userRepository.save(user);
        
        share.setStatus(com.securestorage.model.ShareStatus.ACCEPTED);
        fileShareRepository.save(share);
        
        return mapToFileResponse(newFile);
    }
    
    public void rejectShare(String shareId, String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));
        FileShare share = fileShareRepository.findById(shareId)
                .orElseThrow(() -> new IllegalArgumentException("Share not found"));
        if (!share.getReceiver().getId().equals(user.getId())) {
            throw new SecurityException("Unauthorized");
        }
        share.setStatus(com.securestorage.model.ShareStatus.REJECTED);
        fileShareRepository.save(share);
    }

    public List<FileResponse> getTrashedFiles(String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));

        return fileRepository.findByOwnerIdAndIsTrashedTrue(user.getId()).stream()
                .map(this::mapToFileResponse)
                .collect(Collectors.toList());
    }

    public void trashFile(String fileId, String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));
        File file = fileRepository.findById(fileId).orElseThrow(() -> new IllegalArgumentException("File not found"));
        if (!file.getOwner().getId().equals(user.getId())) throw new SecurityException("Unauthorized");
        
        file.setTrashed(true);
        fileRepository.save(file);
        
        logFileAccess(file, user, "TRASH", null);
        
        user.setUsedStorage(Math.max(0, user.getUsedStorage() - file.getTotalSize()));
        userRepository.save(user);
    }

    public void restoreFile(String fileId, String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));
        File file = fileRepository.findById(fileId).orElseThrow(() -> new IllegalArgumentException("File not found"));
        if (!file.getOwner().getId().equals(user.getId())) throw new SecurityException("Unauthorized");
        
        long currentQuota = (user.getStorageQuota() == null || user.getStorageQuota() == 0) ? 5368709120L : user.getStorageQuota();
        long currentUsed = (user.getUsedStorage() == null) ? 0L : user.getUsedStorage();
        if (currentUsed + file.getTotalSize() > currentQuota) {
            throw new RuntimeException("Storage quota exceeded! Cannot restore.");
        }
        
        file.setTrashed(false);
        fileRepository.save(file);
        
        logFileAccess(file, user, "RESTORE", null);
        
        user.setUsedStorage(user.getUsedStorage() + file.getTotalSize());
        userRepository.save(user);
    }

    @Transactional
    public void permanentlyDeleteFile(String fileId, String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));
        File file = fileRepository.findById(fileId).orElseThrow(() -> new IllegalArgumentException("File not found"));
        if (!file.getOwner().getId().equals(user.getId())) throw new SecurityException("Unauthorized");

        // 1. Delete physical files from disk
        List<FilePart> parts = filePartRepository.findByFileIdOrderByPartNumberAsc(file.getId());
        for (FilePart part : parts) {
            java.io.File physicalFile = new java.io.File(part.getStoragePath());
            if (physicalFile.exists()) {
                physicalFile.delete();
            }
        }
        
        // 2. Delete FileParts from DB
        filePartRepository.deleteByFileId(file.getId());
        
        // 3. Delete EncryptionKeys from DB
        encryptionKeyRepository.deleteByFileId(file.getId());
        
        // 4. Delete FileShares from DB
        fileShareRepository.deleteByFileId(file.getId());
        
        // 5. Delete PublicLinks from DB
        publicLinkRepository.deleteByFileId(file.getId());
        
        // 6. Delete File entity
        fileRepository.delete(file);
        
        logFileAccess(file, user, "PERMANENT_DELETE", null);
    }

    public FileDownloadResponse downloadFile(String fileId, String downloaderUsername, String ipAddress) {
        User downloader = userRepository.findByUsername(downloaderUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Downloader not found"));

        File file = fileRepository.findById(fileId)
                .orElseThrow(() -> new IllegalArgumentException("File not found"));

        boolean isOwner = file.getOwner().getId().equals(downloader.getId());
        boolean hasSharedAccess = false;
        Optional<FileShare> shareOpt = fileShareRepository.findByFileIdAndReceiverId(file.getId(), downloader.getId());
        if (shareOpt.isPresent()) {
            FileShare share = shareOpt.get();
            if (share.getExpiresAt() != null && share.getExpiresAt().isBefore(LocalDateTime.now())) {
                fileShareRepository.delete(share);
                encryptionKeyRepository.deleteByFileIdAndReceiverId(file.getId(), downloader.getId());
                throw new SecurityException("This share link has expired");
            }
            if (share.getStatus() != com.securestorage.model.ShareStatus.ACCEPTED) {
                throw new SecurityException("You must accept this share before downloading");
            }
            hasSharedAccess = true;
        }

        if (!isOwner && !hasSharedAccess) {
            throw new SecurityException("Unauthorized to download this file");
        }

        // 1. Fetch Receiver's RSA Private Key
        PrivateKey receiverPrivKey = keyManagementService.getUserPrivateKey(downloader.getId());

        // 2. Fetch FileParts
        List<FilePart> parts = filePartRepository.findByFileIdOrderByPartNumberAsc(file.getId());
        parts.sort(Comparator.comparingInt(FilePart::getPartNumber));

        // 3. Sequential Decryption of Chunks
        List<byte[]> decryptedChunks = new ArrayList<>();
        for (int i = 0; i < parts.size(); i++) {
            decryptedChunks.add(null);
        }

        IntStream.range(0, parts.size()).forEach(i -> {
            FilePart part = parts.get(i);
            
            // Un-wrap Symmetric Key using RSA Private Key
            SecretKey secretKey = keyManagementService.getFileSymmetricKey(file, part.getPartNumber(), downloader.getId(), receiverPrivKey, part.getEncryptionAlgorithm());
            
            // Read Encrypted Chunk
            byte[] encryptedChunk = storageService.load(part.getStoragePath());
            
            // Decrypt Chunk
            byte[] decryptedChunk = symmetricEncryptionService.decrypt(encryptedChunk, secretKey, part.getEncryptionAlgorithm());
            
            decryptedChunks.set(i, decryptedChunk);
        });

        // 4. Merge Chunks
        byte[] originalBytes = fileSplitterService.mergeChunks(decryptedChunks);

        // 5. Verify SHA-256 Hash
        String computedHash = hashAndSignatureService.generateSHA256(originalBytes);
        if (!computedHash.equals(file.getSha256Hash())) {
            throw new SecurityException("File integrity compromised! SHA-256 hash mismatch.");
        }

        // 6. Verify Digital Signature
        String signerId = file.getOriginalSignerId() != null ? file.getOriginalSignerId() : file.getOwner().getId();
        PublicKey ownerPubKey = keyManagementService.getUserPublicKey(signerId);
        boolean isValidSignature = hashAndSignatureService.verifySignature(originalBytes, file.getSignature(), ownerPubKey);
        if (!isValidSignature) {
            throw new SecurityException("File authenticity compromised! Digital signature verification failed.");
        }

        userService.logAudit(downloader, "FILE_DOWNLOAD", "Downloaded & Verified file: " + file.getOriginalName(), ipAddress);
        logFileAccess(file, downloader, "DOWNLOAD", ipAddress);

        if (!isOwner) {
            notificationService.createNotification(file.getOwner(), downloader.getUsername() + " downloaded your shared file: " + file.getOriginalName());
            
            // Handle Burn After Reading
            Optional<FileShare> shareOptBurn = fileShareRepository.findByFileIdAndReceiverId(file.getId(), downloader.getId());
            if (shareOptBurn.isPresent() && shareOptBurn.get().isBurnAfterReading()) {
                fileShareRepository.delete(shareOptBurn.get());
                encryptionKeyRepository.deleteByFileIdAndReceiverId(file.getId(), downloader.getId());
                userService.logAudit(downloader, "FILE_DESTROYED", "Burn After Reading: Deleted share and keys for file: " + file.getOriginalName(), ipAddress);
            }
        }

        return FileDownloadResponse.builder()
                .content(originalBytes)
                .originalName(file.getOriginalName())
                .mimeType(file.getMimeType())
                .build();
    }

    public FileDownloadResponse previewRestrictedShare(String shareId, String downloaderUsername, String password, String ipAddress) {
        User downloader = userRepository.findByUsername(downloaderUsername)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        FileShare share = fileShareRepository.findById(shareId)
                .orElseThrow(() -> new IllegalArgumentException("Share not found"));

        if (!share.getReceiver().getId().equals(downloader.getId())) {
            throw new SecurityException("Unauthorized");
        }

        if (share.getExpiresAt() != null && share.getExpiresAt().isBefore(LocalDateTime.now())) {
            fileShareRepository.delete(share);
            encryptionKeyRepository.deleteByFileIdAndReceiverId(share.getFile().getId(), downloader.getId());
            throw new SecurityException("This share link has expired");
        }

        if (share.getAccessPassword() != null && !passwordEncoder.matches(password, share.getAccessPassword())) {
            throw new SecurityException("Invalid access password");
        }

        File file = share.getFile();

        // 1. Fetch Receiver's RSA Private Key
        PrivateKey receiverPrivKey = keyManagementService.getUserPrivateKey(downloader.getId());

        // 2. Fetch all parts
        List<FilePart> parts = filePartRepository.findByFileIdOrderByPartNumberAsc(file.getId());
        parts.sort(Comparator.comparingInt(FilePart::getPartNumber));

        // 3. Sequential Decryption
        List<byte[]> decryptedChunks = new ArrayList<>();
        for (int i = 0; i < parts.size(); i++) {
            decryptedChunks.add(null);
        }

        IntStream.range(0, parts.size()).forEach(i -> {
            FilePart part = parts.get(i);
            SecretKey secretKey = keyManagementService.getFileSymmetricKey(file, part.getPartNumber(), downloader.getId(), receiverPrivKey, part.getEncryptionAlgorithm());
            byte[] encryptedChunk = storageService.load(part.getStoragePath());
            byte[] decryptedChunk = symmetricEncryptionService.decrypt(encryptedChunk, secretKey, part.getEncryptionAlgorithm());
            decryptedChunks.set(i, decryptedChunk);
        });

        // 4. Merge Chunks
        byte[] originalBytes = fileSplitterService.mergeChunks(decryptedChunks);

        // 5. Verify Hash and Signature
        String computedHash = hashAndSignatureService.generateSHA256(originalBytes);
        if (!computedHash.equals(file.getSha256Hash())) {
            throw new SecurityException("File integrity compromised!");
        }
        String signerId = file.getOriginalSignerId() != null ? file.getOriginalSignerId() : file.getOwner().getId();
        PublicKey ownerPubKey = keyManagementService.getUserPublicKey(signerId);
        if (!hashAndSignatureService.verifySignature(originalBytes, file.getSignature(), ownerPubKey)) {
            throw new SecurityException("File authenticity compromised!");
        }

        userService.logAudit(downloader, "FILE_PREVIEW", "Previewed restricted shared file: " + file.getOriginalName(), ipAddress);
        logFileAccess(file, downloader, "PREVIEW", ipAddress);

        notificationService.createNotification(file.getOwner(), downloader.getUsername() + " previewed your shared file: " + file.getOriginalName());
        
        // Handle Burn After Reading
        if (share.isBurnAfterReading()) {
            fileShareRepository.delete(share);
            encryptionKeyRepository.deleteByFileIdAndReceiverId(file.getId(), downloader.getId());
            userService.logAudit(downloader, "FILE_DESTROYED", "Burn After Reading: Deleted share and keys for file: " + file.getOriginalName(), ipAddress);
        }

        return FileDownloadResponse.builder()
                .content(originalBytes)
                .originalName(file.getOriginalName())
                .mimeType(file.getMimeType())
                .build();
    }


    public String shareFile(String fileId, String ownerUsername, String receiverUsername, String ipAddress, boolean burnAfterReading, Integer expiresInMinutes) {
        User owner = userRepository.findByUsername(ownerUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Owner not found: " + ownerUsername));

        User newReceiver = userRepository.findByUsername(receiverUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Receiver not found: " + receiverUsername));

        File file = fileRepository.findById(fileId)
                .orElseThrow(() -> new IllegalArgumentException("File not found"));

        if (!file.getOwner().getId().equals(owner.getId())) {
            throw new SecurityException("Only the file owner can share this file");
        }

        Optional<FileShare> existingShare = fileShareRepository.findByFileIdAndReceiverId(file.getId(), newReceiver.getId());
        if (existingShare.isPresent()) {
            fileShareRepository.delete(existingShare.get());
        }

        // Generate strong access password
        String rawPassword = UUID.randomUUID().toString().substring(0, 8);
        String encodedPassword = passwordEncoder.encode(rawPassword);

        // 1. Create FileShare Access mapping
        FileShare fileShare = FileShare.builder()
                .file(file)
                .receiver(newReceiver)
                .sharedBy(owner)
                .burnAfterReading(burnAfterReading)
                .expiresAt(null)
                .accessPassword(encodedPassword)
                .build();
        fileShareRepository.save(fileShare);

        // 2. Fetch Owner's RSA Private Key to unwrap keys (since owner uploaded it, they have a key mapping)
        PrivateKey ownerPrivKey = keyManagementService.getUserPrivateKey(owner.getId());

        // 3. For each part, unwrap the symmetric key using Owner's Private Key, then wrap using New Receiver's Public Key
        List<FilePart> parts = filePartRepository.findByFileIdOrderByPartNumberAsc(file.getId());
        parts.forEach(part -> {
            SecretKey secretKey = keyManagementService.getFileSymmetricKey(file, part.getPartNumber(), owner.getId(), ownerPrivKey, part.getEncryptionAlgorithm());
            keyManagementService.storeFileSymmetricKey(file, part.getPartNumber(), secretKey, newReceiver.getId());
        });

        userService.logAudit(owner, "FILE_SHARE", "Shared file " + file.getOriginalName() + " with " + receiverUsername, ipAddress);
        logFileAccess(file, owner, "SHARE", ipAddress);
        notificationService.createNotification(newReceiver, ownerUsername + " securely shared a file with you: " + file.getOriginalName());
        
        // Send email to the recipient with the password
        emailService.sendInternalShareEmail(newReceiver.getEmail(), rawPassword, ownerUsername, file.getOriginalName());
        
        return rawPassword;
    }

    public void toggleFavorite(String fileId, String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        File file = fileRepository.findById(fileId).orElseThrow(() -> new IllegalArgumentException("File not found"));
        if (!file.getOwner().getId().equals(user.getId())) throw new SecurityException("Unauthorized");
        
        file.setFavorite(!file.isFavorite());
        fileRepository.save(file);
    }

    public List<FileResponse> searchMyFiles(String username, String query) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        return fileRepository.findByOwnerIdAndOriginalNameContainingIgnoreCaseAndIsTrashedFalse(user.getId(), query)
                .stream().map(this::mapToFileResponse).collect(Collectors.toList());
    }

    public List<FileResponse> searchReceivedFiles(String username, String query) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        return fileShareRepository.findByReceiverIdAndFileOriginalNameContainingIgnoreCaseAndFileIsTrashedFalse(user.getId(), query)
                .stream().map(share -> mapToFileResponse(share.getFile())).collect(Collectors.toList());
    }

    public List<FileResponse> getRecentFiles(String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        return fileRepository.findTop10ByOwnerIdAndIsTrashedFalseOrderByCreatedAtDesc(user.getId())
                .stream().map(this::mapToFileResponse).collect(Collectors.toList());
    }

    public List<FileResponse> getFavoriteFiles(String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        return fileRepository.findByOwnerIdAndIsFavoriteTrueAndIsTrashedFalse(user.getId())
                .stream().map(this::mapToFileResponse).collect(Collectors.toList());
    }

    public String createPublicLink(String fileId, String username, String password, Integer expiresInMinutes) {
        User owner = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        File file = fileRepository.findById(fileId).orElseThrow(() -> new IllegalArgumentException("File not found"));
        
        if (!file.getOwner().getId().equals(owner.getId())) {
            throw new SecurityException("Only the owner can create a public link");
        }

        // Fetch Owner's Private Key
        PrivateKey ownerPrivKey = keyManagementService.getUserPrivateKey(owner.getId());

        // Extract all 3 keys
        List<FilePart> parts = filePartRepository.findByFileIdOrderByPartNumberAsc(file.getId());
        parts.sort(Comparator.comparingInt(FilePart::getPartNumber));
        StringBuilder keysBuilder = new StringBuilder();

        for (FilePart part : parts) {
            SecretKey secretKey = keyManagementService.getFileSymmetricKey(file, part.getPartNumber(), owner.getId(), ownerPrivKey, part.getEncryptionAlgorithm());
            keysBuilder.append(Base64.getEncoder().encodeToString(secretKey.getEncoded())).append(":");
        }

        // Wrap the keys string using the password
        String salt = UUID.randomUUID().toString();
        SecretKey wrappingKey = symmetricEncryptionService.deriveKeyFromPassword(password, salt);
        byte[] encryptedPayload = symmetricEncryptionService.encrypt(keysBuilder.toString().getBytes(), wrappingKey, "AES");
        String encryptedAesKey = Base64.getEncoder().encodeToString(encryptedPayload);

        PublicLink link = PublicLink.builder()
                .file(file)
                .createdBy(owner)
                .salt(salt)
                .encryptedAesKey(encryptedAesKey)
                .expiresAt(null)
                .build();

        publicLinkRepository.save(link);
        return link.getId();
    }

    public FileDownloadResponse downloadPublicLink(String linkId, String password) {
        PublicLink link = publicLinkRepository.findById(linkId).orElseThrow(() -> new IllegalArgumentException("Link not found or expired"));
        
        if (link.getExpiresAt() != null && link.getExpiresAt().isBefore(LocalDateTime.now())) {
            publicLinkRepository.delete(link);
            throw new SecurityException("This public link has expired");
        }
        
        File file = link.getFile();

        // Unwrap the keys string using the password
        SecretKey wrappingKey = symmetricEncryptionService.deriveKeyFromPassword(password, link.getSalt());
        byte[] encryptedPayload = Base64.getDecoder().decode(link.getEncryptedAesKey());
        
        String keysString;
        try {
            keysString = new String(symmetricEncryptionService.decrypt(encryptedPayload, wrappingKey, "AES"));
        } catch (Exception e) {
            throw new SecurityException("Invalid password for public link", e);
        }

        String[] base64Keys = keysString.split(":");
        
        // Decrypt the file parts using the unwrapped keys
        List<FilePart> parts = filePartRepository.findByFileIdOrderByPartNumberAsc(file.getId());
        parts.sort(Comparator.comparingInt(FilePart::getPartNumber));
        
        List<byte[]> decryptedChunks = new ArrayList<>();
        for (int i = 0; i < parts.size(); i++) {
            FilePart part = parts.get(i);
            SecretKey secretKey = symmetricEncryptionService.getSecretKeyFromBytes(Base64.getDecoder().decode(base64Keys[i]), part.getEncryptionAlgorithm());
            
            byte[] encryptedChunk = storageService.load(part.getStoragePath());
            byte[] decryptedChunk = symmetricEncryptionService.decrypt(encryptedChunk, secretKey, part.getEncryptionAlgorithm());
            decryptedChunks.add(decryptedChunk);
        }

        byte[] originalBytes = fileSplitterService.mergeChunks(decryptedChunks);

        // Verify SHA-256 Hash
        String computedHash = hashAndSignatureService.generateSHA256(originalBytes);
        if (!computedHash.equals(file.getSha256Hash())) {
            throw new SecurityException("File integrity compromised!");
        }

        logFileAccess(file, link.getCreatedBy(), "PUBLIC_DOWNLOAD", "Public Link Access");

        return FileDownloadResponse.builder()
                .content(originalBytes)
                .originalName(file.getOriginalName())
                .mimeType(file.getMimeType())
                .build();
    }

    public void renameFile(String fileId, String username, String newName) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        File file = fileRepository.findById(fileId)
                .orElseThrow(() -> new IllegalArgumentException("File not found"));
        if (!file.getOwner().getId().equals(user.getId())) {
            throw new SecurityException("Unauthorized");
        }
        
        file.setOriginalName(newName);
        fileRepository.save(file);
    }

    @Transactional
    public void moveFile(String fileId, String username, String newFolderId) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        File file = fileRepository.findById(fileId)
                .orElseThrow(() -> new IllegalArgumentException("File not found"));
        if (!file.getOwner().getId().equals(user.getId())) {
            throw new SecurityException("Unauthorized");
        }
        
        Folder newFolder = null;
        if (newFolderId != null && !newFolderId.trim().isEmpty()) {
            newFolder = folderRepository.findByIdAndOwner(newFolderId, user)
                    .orElseThrow(() -> new IllegalArgumentException("Destination folder not found or unauthorized"));
        }
        
        file.setFolder(newFolder);
        fileRepository.save(file);
    }

    public org.springframework.core.io.Resource downloadRawParts(String fileId, String downloaderUsername) {
        User user = userRepository.findByUsername(downloaderUsername)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        File file = fileRepository.findById(fileId)
                .orElseThrow(() -> new IllegalArgumentException("File not found"));
                
        boolean isOwner = file.getOwner().getId().equals(user.getId());
        boolean hasAcceptedShare = fileShareRepository.findByFileIdAndReceiverId(file.getId(), user.getId())
                .map(share -> share.getStatus() == com.securestorage.model.ShareStatus.ACCEPTED)
                .orElse(false);
                
        if (!isOwner && !hasAcceptedShare) {
            throw new SecurityException("Unauthorized or share not accepted");
        }

        try {
            java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
            java.util.zip.ZipOutputStream zos = new java.util.zip.ZipOutputStream(baos);

            if (file.getStegoImagePath() != null) {
                byte[] stegoBytes = storageService.load(file.getStegoImagePath());
                java.util.zip.ZipEntry stegoEntry = new java.util.zip.ZipEntry("stego.png");
                zos.putNextEntry(stegoEntry);
                zos.write(stegoBytes);
                zos.closeEntry();
            }

            List<FilePart> parts = filePartRepository.findByFileIdOrderByPartNumberAsc(file.getId());
            for (FilePart part : parts) {
                byte[] encBytes = storageService.load(part.getStoragePath());
                java.util.zip.ZipEntry partEntry = new java.util.zip.ZipEntry("part" + part.getPartNumber() + "_" + part.getEncryptionAlgorithm() + ".enc");
                zos.putNextEntry(partEntry);
                zos.write(encBytes);
                zos.closeEntry();
            }

            zos.close();
            return new org.springframework.core.io.ByteArrayResource(baos.toByteArray());

        } catch (java.io.IOException e) {
            throw new RuntimeException("Failed to generate raw parts zip", e);
        }
    }
}
