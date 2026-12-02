package com.securestorage.repository;

import com.securestorage.model.FileShare;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface FileShareRepository extends JpaRepository<FileShare, String> {
    List<FileShare> findByFileId(String fileId);
    List<FileShare> findByReceiverId(String receiverId);
    Optional<FileShare> findByFileIdAndReceiverId(String fileId, String receiverId);
    List<FileShare> findByReceiverIdAndFileOriginalNameContainingIgnoreCaseAndFileIsTrashedFalse(String receiverId, String query);
    void deleteByFileId(String fileId);
}
