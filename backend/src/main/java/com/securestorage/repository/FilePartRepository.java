package com.securestorage.repository;

import com.securestorage.model.FilePart;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface FilePartRepository extends JpaRepository<FilePart, String> {
    List<FilePart> findByFileIdOrderByPartNumberAsc(String fileId);
    void deleteByFileId(String fileId);
}
