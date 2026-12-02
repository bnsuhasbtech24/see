package com.securestorage.dto;

import lombok.Builder;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@Builder
public class NotificationResponse {
    private String id;
    private String message;
    private boolean isRead;
    private LocalDateTime createdAt;
}
