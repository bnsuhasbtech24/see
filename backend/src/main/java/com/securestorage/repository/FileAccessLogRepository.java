package com.securestorage.repository;

import com.securestorage.model.FileAccessLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FileAccessLogRepository extends JpaRepository<FileAccessLog, String> {
    Page<FileAccessLog> findByFileId(String fileId, Pageable pageable);
}
