package com.securestorage.service.file;

import org.springframework.stereotype.Service;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

@Service
public class FileSplitterService {

    public List<byte[]> splitFile(byte[] data, int numChunks) {
        if (numChunks <= 0) {
            throw new IllegalArgumentException("Number of chunks must be greater than 0");
        }
        List<byte[]> chunks = new ArrayList<>();
        int chunkSize = (int) Math.ceil((double) data.length / numChunks);
        int offset = 0;

        for (int i = 0; i < numChunks; i++) {
            int length = Math.min(chunkSize, data.length - offset);
            byte[] chunk = new byte[length];
            System.arraycopy(data, offset, chunk, 0, length);
            chunks.add(chunk);
            offset += length;
        }
        return chunks;
    }

    public byte[] mergeChunks(List<byte[]> chunks) {
        try (ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            for (byte[] chunk : chunks) {
                outputStream.write(chunk);
            }
            return outputStream.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException("Failed to merge file chunks", e);
        }
    }
}
