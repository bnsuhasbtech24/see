package com.securestorage.repository;

import com.securestorage.model.PublicLink;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PublicLinkRepository extends JpaRepository<PublicLink, String> {
    Optional<PublicLink> findById(String id);
    void deleteByFileId(String fileId);
}
