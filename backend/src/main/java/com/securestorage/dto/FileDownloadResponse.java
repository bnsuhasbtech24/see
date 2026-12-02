package com.securestorage.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class FileDownloadResponse {
    private byte[] content;
    private String originalName;
    private String mimeType;
}
