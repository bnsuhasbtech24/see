package com.securestorage.repository;

import com.securestorage.model.Folder;
import com.securestorage.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FolderRepository extends JpaRepository<Folder, String> {
    List<Folder> findByOwner(User owner);
    List<Folder> findByOwnerAndParentFolderIsNull(User owner);
    List<Folder> findByOwnerAndParentFolder_Id(User owner, String parentFolderId);
    Optional<Folder> findByIdAndOwner(String id, User owner);
}
