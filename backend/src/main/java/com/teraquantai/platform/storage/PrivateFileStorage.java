package com.teraquantai.platform.storage;

import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.core.sync.RequestBody;

@Service
public class PrivateFileStorage {
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("pdf", "ppt", "pptx");

    private final Path root;
    private final long maxBytes;
    private final String provider;
    private final String bucket;
    private final S3Client s3;

    public PrivateFileStorage(
            @Value("${app.storage.provider:local}") String provider,
            @Value("${app.storage.local-root:../.private-storage}") String root,
            @Value("${app.storage.max-file-size-bytes:52428800}") long maxBytes,
            @Value("${app.storage.r2.endpoint:}") String endpoint,
            @Value("${app.storage.r2.bucket:}") String bucket,
            @Value("${app.storage.r2.region:auto}") String region,
            @Value("${app.storage.r2.access-key-id:}") String accessKeyId,
            @Value("${app.storage.r2.secret-access-key:}") String secretAccessKey) throws IOException {
        this.provider = provider == null ? "local" : provider.trim().toLowerCase();
        this.maxBytes = maxBytes;
        this.bucket = bucket == null ? "" : bucket.trim();
        if (!Set.of("local", "r2").contains(this.provider)) {
            throw new IllegalStateException("FILE_STORAGE_PROVIDER must be either 'local' or 'r2'.");
        }

        if ("r2".equals(this.provider)) {
            if (endpoint == null || endpoint.isBlank() || this.bucket.isBlank()
                    || accessKeyId == null || accessKeyId.isBlank()
                    || secretAccessKey == null || secretAccessKey.isBlank()) {
                throw new IllegalStateException("R2 storage is selected but one or more R2 settings are missing.");
            }
            this.root = null;
            this.s3 = S3Client.builder()
                .endpointOverride(URI.create(endpoint.trim()))
                .region(Region.of(region == null || region.isBlank() ? "auto" : region.trim()))
                .credentialsProvider(StaticCredentialsProvider.create(
                    AwsBasicCredentials.create(accessKeyId.trim(), secretAccessKey)))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .build();
        } else {
            this.root = Path.of(root).toAbsolutePath().normalize();
            Files.createDirectories(this.root);
            this.s3 = null;
        }
    }

    /** Stores validated PDF/PPT/PPTX bytes in local private storage or the configured private R2 bucket. */
    public String store(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) throw new IllegalArgumentException("A report file is required.");
        if (file.getSize() > maxBytes) throw new IllegalArgumentException("The report exceeds the configured file-size limit.");

        String original = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        String extension = extensionOf(original);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new IllegalArgumentException("Only PDF, PPT and PPTX files are accepted.");
        }

        byte[] bytes = file.getBytes();
        if (!hasExpectedSignature(extension, bytes)) {
            throw new IllegalArgumentException("The uploaded file content does not match its file extension.");
        }

        String key = UUID.randomUUID() + "." + extension;
        if ("r2".equals(provider)) {
            String contentType = switch (extension) {
                case "pdf" -> "application/pdf";
                case "ppt" -> "application/vnd.ms-powerpoint";
                default -> "application/vnd.openxmlformats-officedocument.presentationml.presentation";
            };
            s3.putObject(PutObjectRequest.builder()
                    .bucket(bucket).key(key).contentType(contentType)
                    .contentLength((long) bytes.length).build(),
                RequestBody.fromBytes(bytes));
        } else {
            Path destination = root.resolve(key).normalize();
            if (!destination.getParent().equals(root)) throw new SecurityException("Invalid storage key.");
            Files.write(destination, bytes);
        }
        return key;
    }

    /** Deletes a file addressed by a validated opaque storage key. */
    public void delete(String storageKey) throws IOException {
        validateKey(storageKey);
        if ("r2".equals(provider)) {
            s3.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(storageKey).build());
        } else {
            Files.deleteIfExists(resolve(storageKey));
        }
    }

    /** Reads a private object for an authenticated and authorized application download. */
    public byte[] read(String storageKey) throws IOException {
        validateKey(storageKey);
        if ("r2".equals(provider)) {
            return s3.getObjectAsBytes(GetObjectRequest.builder()
                .bucket(bucket).key(storageKey).build()).asByteArray();
        }
        return Files.readAllBytes(resolve(storageKey));
    }

    /** Local-only path resolution retained for local maintenance; report delivery must use a private download service. */
    public Path resolve(String storageKey) {
        validateKey(storageKey);
        if ("r2".equals(provider)) {
            throw new IllegalStateException("R2 objects do not have a local filesystem path.");
        }
        Path resolved = root.resolve(storageKey).normalize();
        if (!resolved.getParent().equals(root)) throw new SecurityException("Invalid storage key.");
        return resolved;
    }

    private void validateKey(String storageKey) {
        if (storageKey == null || !storageKey.matches("[0-9a-fA-F-]{36}\\.(pdf|ppt|pptx)")) {
            throw new IllegalArgumentException("Invalid private storage key.");
        }
    }

    private boolean hasExpectedSignature(String extension, byte[] bytes) {
        if ("pdf".equals(extension)) {
            return bytes.length >= 5 && bytes[0] == '%' && bytes[1] == 'P'
                && bytes[2] == 'D' && bytes[3] == 'F' && bytes[4] == '-';
        }
        if ("ppt".equals(extension)) {
            return bytes.length >= 8 && (bytes[0] & 0xff) == 0xD0
                && (bytes[1] & 0xff) == 0xCF && (bytes[2] & 0xff) == 0x11
                && (bytes[3] & 0xff) == 0xE0 && (bytes[4] & 0xff) == 0xA1
                && (bytes[5] & 0xff) == 0xB1 && (bytes[6] & 0xff) == 0x1A
                && (bytes[7] & 0xff) == 0xE1;
        }
        return bytes.length >= 4 && bytes[0] == 'P' && bytes[1] == 'K'
            && bytes[2] == 3 && bytes[3] == 4;
    }

    private String extensionOf(String filename) {
        int dot = filename.lastIndexOf('.');
        return dot < 0 ? "" : filename.substring(dot + 1).toLowerCase();
    }

    @PreDestroy
    public void close() {
        if (s3 != null) s3.close();
    }
}