package com.securestorage.controller;

import com.securestorage.model.EncryptionKey;
import com.securestorage.model.File;
import com.securestorage.model.UserKey;
import com.securestorage.repository.EncryptionKeyRepository;
import com.securestorage.repository.FileRepository;
import com.securestorage.repository.UserKeyRepository;
import com.securestorage.dto.ApiResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import com.securestorage.model.FilePart;
import com.securestorage.repository.FilePartRepository;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Base64;
import java.util.Optional;

@RestController
@RequestMapping("/api/v1/audit")
public class AuditController {

    @Autowired
    private FileRepository fileRepository;

    @Autowired
    private EncryptionKeyRepository encryptionKeyRepository;

    @Autowired
    private UserKeyRepository userKeyRepository;

    @Autowired
    private FilePartRepository filePartRepository;

    @Value("${app.storage.upload-dir}")
    private String uploadDir;

    @GetMapping("/prove-encryption")
    @PreAuthorize("hasRole('USER')") // Normally this would be hasRole('ADMIN') or 'INVIGILATOR'
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getAuditProof() {
        List<File> files = fileRepository.findAll();
        List<Map<String, Object>> proofs = new ArrayList<>();

        for (File file : files) {
            Map<String, Object> proof = new HashMap<>();
            proof.put("fileId", file.getId());
            proof.put("originalName", file.getOriginalName());
            proof.put("sha256Hash", file.getSha256Hash());
            proof.put("createdAt", file.getCreatedAt());

            List<EncryptionKey> keys = encryptionKeyRepository.findByFileId(file.getId());
            if (!keys.isEmpty()) {
                EncryptionKey firstKey = keys.get(0);
                proof.put("rsaWrappedAesKey", firstKey.getEncryptedSymmetricKey());
                
                Optional<UserKey> receiverKey = userKeyRepository.findByUserId(firstKey.getReceiver().getId());
                receiverKey.ifPresent(userKey -> proof.put("receiverPublicKey", userKey.getPublicKey()));

                // Read first 128 bytes of the physical encrypted file chunk to show it is ciphertext
                try {
                    List<FilePart> parts = filePartRepository.findByFileIdOrderByPartNumberAsc(file.getId());
                    if (!parts.isEmpty()) {
                        FilePart targetPart = parts.stream()
                                .filter(p -> p.getPartNumber() == firstKey.getPartNumber())
                                .findFirst()
                                .orElse(parts.get(0));

                        Path chunkPath = Paths.get(uploadDir).resolve(targetPart.getStoragePath());
                        if (Files.exists(chunkPath)) {
                            byte[] allBytes = Files.readAllBytes(chunkPath);
                            int readLen = Math.min(128, allBytes.length);
                            byte[] snippet = new byte[readLen];
                            System.arraycopy(allBytes, 0, snippet, 0, readLen);
                            proof.put("physicalCiphertextSnippetBase64", Base64.getEncoder().encodeToString(snippet));
                            proof.put("totalPhysicalSize", allBytes.length);
                        } else {
                            proof.put("physicalCiphertextSnippetBase64", "File physical chunk missing on disk");
                        }
                    } else {
                        proof.put("physicalCiphertextSnippetBase64", "No file parts found in database");
                    }
                } catch (Exception e) {
                    proof.put("physicalCiphertextSnippetBase64", "Error reading file: " + e.getMessage());
                }
            }
            proofs.add(proof);
        }

        return ResponseEntity.ok(ApiResponse.success(proofs, "Audit proof generated"));
    }
}
