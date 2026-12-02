package com.securestorage.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FileResponse {
    private String id;
    private String originalName;
    private String mimeType;
    private Long totalSize;
    private String sha256Hash;
    private LocalDateTime createdAt;
    private Integer version;
    private String parentFileId;
    private boolean favorite;
    private String shareStatus;
    private String shareId;
    private boolean burnAfterReading;
    private LocalDateTime expiresAt;
}
