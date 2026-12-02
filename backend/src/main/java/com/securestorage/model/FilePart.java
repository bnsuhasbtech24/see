package com.securestorage.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "file_parts", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"file_id", "part_number"})
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FilePart {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "file_id", nullable = false)
    private File file;

    @Column(name = "part_number", nullable = false)
    private Integer partNumber;

    @Column(name = "storage_path", nullable = false, length = 512)
    private String storagePath;

    @Column(name = "part_size", nullable = false)
    private Long partSize;

    @Column(name = "encryption_algorithm", nullable = false, length = 50)
    private String encryptionAlgorithm;
}
