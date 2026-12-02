package com.securestorage.repository;

import com.securestorage.model.File;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface FileRepository extends JpaRepository<File, String> {
    List<File> findByOwnerIdAndIsTrashedFalseAndFolderIsNull(String ownerId);
    List<File> findByOwnerIdAndIsTrashedFalseAndFolderId(String ownerId, String folderId);
    List<File> findByOwnerIdAndIsTrashedTrue(String ownerId);
    List<File> findByOriginalFileIdOrderByVersionAsc(String originalFileId);
    boolean existsByFolderId(String folderId);
    List<File> findByFolderId(String folderId);
    
    List<File> findByOwnerIdAndOriginalNameContainingIgnoreCaseAndIsTrashedFalse(String ownerId, String query);
    List<File> findTop10ByOwnerIdAndIsTrashedFalseOrderByCreatedAtDesc(String ownerId);
    List<File> findByOwnerIdAndIsFavoriteTrueAndIsTrashedFalse(String ownerId);
}
