package com.ecommerce.service;

import com.ecommerce.exception.BadRequestException;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class FileStorageService {

    private static final String UPLOAD_URL_PREFIX = "/uploads/";
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("png", "jpg", "jpeg", "gif", "webp", "svg");
    private static final Map<String, String> CONTENT_TYPE_TO_EXTENSION = Map.of(
            "image/png", "png",
            "image/jpeg", "jpg",
            "image/jpg", "jpg",
            "image/gif", "gif",
            "image/webp", "webp",
            "image/svg+xml", "svg"
    );

    private final Path uploadLocation;

    public FileStorageService(@Value("${app.upload.dir:uploads}") String uploadDir) {
        this.uploadLocation = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    @PostConstruct
    public void init() {
        ensureDirectoryExists();
    }

    public String storeFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Uploaded image file cannot be empty.");
        }

        String originalFilename = StringUtils.cleanPath(file.getOriginalFilename() != null ? file.getOriginalFilename() : "");
        if (originalFilename.contains("..")) {
            throw new BadRequestException("Invalid file path sequence in filename: " + originalFilename);
        }

        String extension = resolveImageExtension(originalFilename, file.getContentType());
        String storedFilename = UUID.randomUUID() + "." + extension;

        ensureDirectoryExists();
        Path targetLocation = this.uploadLocation.resolve(storedFilename).normalize();
        if (!targetLocation.startsWith(this.uploadLocation)) {
            throw new BadRequestException("Cannot store file outside configured upload directory.");
        }

        try (InputStream inputStream = file.getInputStream()) {
            Files.copy(inputStream, targetLocation, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to store uploaded file '" + originalFilename + "'", ex);
        }

        return UPLOAD_URL_PREFIX + storedFilename;
    }

    public void deleteFile(String fileUrl) {
        if (fileUrl == null || !fileUrl.startsWith(UPLOAD_URL_PREFIX)) {
            return;
        }
        String relativeFilename = fileUrl.substring(UPLOAD_URL_PREFIX.length());
        if (relativeFilename.isBlank() || relativeFilename.contains("..")) {
            return;
        }
        Path target = this.uploadLocation.resolve(relativeFilename).normalize();
        if (!target.startsWith(this.uploadLocation)) {
            return;
        }
        try {
            Files.deleteIfExists(target);
        } catch (IOException ignored) {
            // Best-effort cleanup of orphaned uploaded files
        }
    }

    public Path getUploadLocation() {
        return uploadLocation;
    }

    private void ensureDirectoryExists() {
        try {
            Files.createDirectories(this.uploadLocation);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not create upload directory: " + this.uploadLocation, ex);
        }
    }

    private String resolveImageExtension(String originalFilename, String contentType) {
        int dotIndex = originalFilename.lastIndexOf('.');
        if (dotIndex >= 0 && dotIndex < originalFilename.length() - 1) {
            String ext = originalFilename.substring(dotIndex + 1).toLowerCase(Locale.ROOT);
            if (!ALLOWED_EXTENSIONS.contains(ext)) {
                throw new BadRequestException("Unsupported image extension '." + ext + "'. Allowed: png, jpg, jpeg, gif, webp, svg.");
            }
            return ext;
        }

        if (contentType != null) {
            String normalizedContentType = contentType.toLowerCase(Locale.ROOT).split(";")[0].trim();
            String mappedExt = CONTENT_TYPE_TO_EXTENSION.get(normalizedContentType);
            if (mappedExt != null) {
                return mappedExt;
            }
        }

        throw new BadRequestException("Only valid image files (png, jpg, jpeg, gif, webp, svg) are allowed.");
    }
}
