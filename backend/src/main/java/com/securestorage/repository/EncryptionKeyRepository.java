package com.securestorage.repository;

import com.securestorage.model.EncryptionKey;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;
import java.util.List;

@Repository
public interface EncryptionKeyRepository extends JpaRepository<EncryptionKey, String> {
    Optional<EncryptionKey> findByFileIdAndPartNumberAndReceiverId(String fileId, Integer partNumber, String receiverId);
    List<EncryptionKey> findByFileId(String fileId);
    void deleteByFileIdAndReceiverId(String fileId, String receiverId);
    void deleteByFileId(String fileId);
}
