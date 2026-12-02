package com.securestorage.dto;

import lombok.Builder;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@Builder
public class UserDTO {
    private String id;
    private String username;
    private String email;
    private String status;
    private LocalDateTime createdAt;
}
