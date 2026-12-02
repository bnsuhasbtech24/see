package com.securestorage.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class AdminDashboardStatsResponse {
    private long totalUsers;
    private long totalFiles;
    private long activeUsers;
    private long suspendedUsers;
}
