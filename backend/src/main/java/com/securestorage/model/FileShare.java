package com.securestorage.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;

@Entity
@Table(name = "file_shares")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FileShare {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "file_id", nullable = false)
    private File file;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "receiver_id", nullable = false)
    private User receiver;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shared_by_id", nullable = false)
    private User sharedBy;

    @Column(name = "shared_at", updatable = false)
    private LocalDateTime sharedAt;

    @Builder.Default
    @Column(name = "burn_after_reading", nullable = false)
    private boolean burnAfterReading = false;

    @Column(name = "expires_at")
    private LocalDateTime expiresAt;

    @Column(name = "access_password")
    private String accessPassword;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @Builder.Default
    private ShareStatus status = ShareStatus.PENDING;

    @PrePersist
    protected void onCreate() {
        sharedAt = LocalDateTime.now();
    }
}
