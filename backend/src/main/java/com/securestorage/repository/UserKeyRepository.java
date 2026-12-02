package com.securestorage.repository;

import com.securestorage.model.UserKey;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;

@Repository
public interface UserKeyRepository extends JpaRepository<UserKey, String> {
    Optional<UserKey> findByUserId(String userId);
}
