package com.carbon.carbondet.service;

import com.carbon.carbondet.entity.OrganizationDocument;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Service
public class OrganizationDocumentStorageService {

    public static final long MAX_DOCUMENT_SIZE_BYTES = 5L * 1024 * 1024; // 5 MB
    public static final String CONTENT_TYPE_DOC = "application/msword";
    public static final String CONTENT_TYPE_DOCX =
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("pdf", "doc", "docx", "jpg", "jpeg", "png");
    private static final Map<String, String> EXTENSION_TO_CANONICAL_TYPE = Map.of(
            "pdf", MediaType.APPLICATION_PDF_VALUE,
            "doc", CONTENT_TYPE_DOC,
            "docx", CONTENT_TYPE_DOCX,
            "png", MediaType.IMAGE_PNG_VALUE,
            "jpg", MediaType.IMAGE_JPEG_VALUE,
            "jpeg", MediaType.IMAGE_JPEG_VALUE
    );
    private static final Map<String, String> MIME_TO_CANONICAL_TYPE = Map.of(
            "application/pdf", MediaType.APPLICATION_PDF_VALUE,
            "image/png", MediaType.IMAGE_PNG_VALUE,
            "image/jpeg", MediaType.IMAGE_JPEG_VALUE,
            "image/jpg", MediaType.IMAGE_JPEG_VALUE,
            "application/msword", CONTENT_TYPE_DOC,
            "application/vnd.ms-word", CONTENT_TYPE_DOC,
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document", CONTENT_TYPE_DOCX
    );

    private final Path storageRoot;

    public record StoredDocumentMeta(
            String originalFileName,
            String storageKey,
            String contentType,
            long fileSize
    ) {}

    public record DocumentContent(
            byte[] data,
            MediaType mediaType,
            String originalFileName
    ) {}

    public OrganizationDocumentStorageService(
            @Value("${carbon.upload.org-docs-dir:uploads/org-documents}") String storageDir) {
        this.storageRoot = Paths.get(storageDir).toAbsolutePath().normalize();
    }

    public StoredDocumentMeta validateAndStore(Long organizationId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Uploaded document cannot be empty");
        }
        if (file.getSize() > MAX_DOCUMENT_SIZE_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Document size must not exceed 5 MB");
        }

        String rawName = file.getOriginalFilename();
        String safeOriginalName = sanitizeOriginalFilename(rawName);
        String extension = extractExtension(safeOriginalName);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Unsupported file type. Allowed formats: PDF, DOC, DOCX, JPG, JPEG, PNG");
        }

        String rawContentType = file.getContentType() != null
                ? file.getContentType().trim().toLowerCase(Locale.ROOT)
                : "";
        boolean isWordExtension = "doc".equals(extension) || "docx".equals(extension);
        boolean isGenericOctetOrBlank = rawContentType.isBlank()
                || MediaType.APPLICATION_OCTET_STREAM_VALUE.equals(rawContentType);
        String canonicalContentType = (isWordExtension && isGenericOctetOrBlank)
                ? EXTENSION_TO_CANONICAL_TYPE.get(extension)
                : MIME_TO_CANONICAL_TYPE.get(rawContentType);
        if (canonicalContentType == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Unsupported document MIME type. Allowed formats: PDF, DOC, DOCX, JPG, JPEG, PNG");
        }
        if (!mimeMatchesExtension(canonicalContentType, extension)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Document file extension does not match its MIME type");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unable to read uploaded document");
        }
        if (bytes.length == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Uploaded document cannot be empty");
        }
        if (bytes.length > MAX_DOCUMENT_SIZE_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Document size must not exceed 5 MB");
        }
        if (!hasValidSignature(bytes, canonicalContentType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Uploaded document content does not match PDF, DOC, DOCX, JPG, JPEG, or PNG format");
        }

        String normalizedExt = "jpeg".equals(extension) ? "jpg" : extension;
        String storageKey = "org-" + organizationId + "-" + UUID.randomUUID() + "." + normalizedExt;

        try {
            Files.createDirectories(storageRoot);
            Path targetPath = storageRoot.resolve(storageKey).normalize();
            if (!targetPath.startsWith(storageRoot)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid document storage path");
            }
            Files.write(targetPath, bytes);
            registerRollbackCleanup(targetPath);
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Unable to store verification document");
        }

        return new StoredDocumentMeta(safeOriginalName, storageKey, canonicalContentType, bytes.length);
    }

    public DocumentContent loadContent(OrganizationDocument document) {
        if (document == null || document.getStorageKey() == null || document.getStorageKey().isBlank()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found");
        }

        Path resolved = storageRoot.resolve(document.getStorageKey()).normalize();
        if (!resolved.startsWith(storageRoot) || !Files.exists(resolved)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Stored document file not found");
        }

        try {
            byte[] data = Files.readAllBytes(resolved);
            MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;
            if (document.getContentType() != null && !document.getContentType().isBlank()) {
                mediaType = MediaType.parseMediaType(document.getContentType());
            }
            return new DocumentContent(data, mediaType, sanitizeOriginalFilename(document.getOriginalFileName()));
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Unable to read verification document");
        }
    }

    public void deleteStoredDocumentsQuietly(List<String> storageKeys) {
        if (storageKeys == null || storageKeys.isEmpty()) {
            return;
        }
        for (String storageKey : storageKeys) {
            if (storageKey == null || storageKey.isBlank()) {
                continue;
            }
            try {
                Path resolved = storageRoot.resolve(storageKey).normalize();
                if (resolved.startsWith(storageRoot)) {
                    Files.deleteIfExists(resolved);
                }
            } catch (IOException ignored) {
                // Best-effort cleanup of stored document files
            }
        }
    }

    private void registerRollbackCleanup(Path path) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) {
                        try {
                            Files.deleteIfExists(path);
                        } catch (IOException ignored) {
                            // Best-effort cleanup on rollback
                        }
                    }
                }
            });
        }
    }

    private String sanitizeOriginalFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            return "document";
        }
        String base = Paths.get(filename.replace("\\", "/")).getFileName().toString();
        String sanitized = base.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (sanitized.length() > 200) {
            sanitized = sanitized.substring(sanitized.length() - 200);
        }
        return sanitized.isBlank() ? "document" : sanitized;
    }

    private String extractExtension(String filename) {
        int idx = filename.lastIndexOf('.');
        if (idx < 0 || idx == filename.length() - 1) {
            return "";
        }
        return filename.substring(idx + 1).toLowerCase(Locale.ROOT);
    }

    private boolean mimeMatchesExtension(String canonicalMime, String ext) {
        return switch (canonicalMime) {
            case MediaType.APPLICATION_PDF_VALUE -> "pdf".equals(ext);
            case CONTENT_TYPE_DOC -> "doc".equals(ext);
            case CONTENT_TYPE_DOCX -> "docx".equals(ext);
            case MediaType.IMAGE_PNG_VALUE -> "png".equals(ext);
            case MediaType.IMAGE_JPEG_VALUE -> "jpg".equals(ext) || "jpeg".equals(ext);
            default -> false;
        };
    }

    private boolean hasValidSignature(byte[] bytes, String canonicalMime) {
        return switch (canonicalMime) {
            case MediaType.APPLICATION_PDF_VALUE -> bytes.length >= 5
                    && bytes[0] == '%' && bytes[1] == 'P' && bytes[2] == 'D' && bytes[3] == 'F' && bytes[4] == '-';
            case CONTENT_TYPE_DOC -> isValidLegacyWordSignature(bytes);
            case CONTENT_TYPE_DOCX -> isValidDocxPackage(bytes);
            case MediaType.IMAGE_PNG_VALUE -> bytes.length >= 8
                    && (bytes[0] & 0xFF) == 0x89
                    && bytes[1] == 0x50
                    && bytes[2] == 0x4E
                    && bytes[3] == 0x47
                    && bytes[4] == 0x0D
                    && bytes[5] == 0x0A
                    && bytes[6] == 0x1A
                    && bytes[7] == 0x0A;
            case MediaType.IMAGE_JPEG_VALUE -> bytes.length >= 3
                    && (bytes[0] & 0xFF) == 0xFF
                    && (bytes[1] & 0xFF) == 0xD8
                    && (bytes[2] & 0xFF) == 0xFF;
            default -> false;
        };
    }

    private boolean isValidLegacyWordSignature(byte[] bytes) {
        boolean isOle2 = bytes.length >= 8
                && (bytes[0] & 0xFF) == 0xD0
                && (bytes[1] & 0xFF) == 0xCF
                && (bytes[2] & 0xFF) == 0x11
                && (bytes[3] & 0xFF) == 0xE0
                && (bytes[4] & 0xFF) == 0xA1
                && (bytes[5] & 0xFF) == 0xB1
                && (bytes[6] & 0xFF) == 0x1A
                && (bytes[7] & 0xFF) == 0xE1;
        boolean isRtf = bytes.length >= 5
                && bytes[0] == '{'
                && bytes[1] == '\\'
                && bytes[2] == 'r'
                && bytes[3] == 't'
                && bytes[4] == 'f';
        return isOle2 || isRtf;
    }

    private boolean isValidDocxPackage(byte[] bytes) {
        if (bytes.length < 4
                || bytes[0] != 0x50
                || bytes[1] != 0x4B
                || bytes[2] != 0x03
                || bytes[3] != 0x04) {
            return false;
        }
        boolean hasWordPart = false;
        boolean hasContentTypes = false;
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                String name = entry.getName();
                if ("[Content_Types].xml".equals(name)) {
                    hasContentTypes = true;
                } else if (name.startsWith("word/")) {
                    hasWordPart = true;
                }
                if (hasWordPart || hasContentTypes) {
                    return true;
                }
            }
        } catch (IOException ex) {
            return false;
        }
        return false;
    }
}
