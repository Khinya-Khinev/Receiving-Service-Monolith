package com.waregang.receivingservice.common.fileutils;

import com.khinya.exceptionhandling.application.AppException;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;

/**
 * Reusable multipart file validation, filename sanitization, UTF-8 decoding, and hashing helpers.
 */
public final class FileUtils {

    private static final String FILENAME = "filename";
    private static final String FORBIDDEN_FILENAME_CHARS = "<>:\"|?*";

    private FileUtils() {}

    public static String validateAndNormalizeFilename(
            MultipartFile file,
            long maxFileSizeBytes,
            Set<String> allowedExtensions,
            Set<String> allowedContentTypes
    ) {
        if (file == null || file.isEmpty())
            throw AppException.of(FileErrorCode.EMPTY_FILE);

        if (file.getSize() > maxFileSizeBytes) {
            throw AppException.of(FileErrorCode.FILE_TOO_LARGE)
                    .with("maxFileSizeBytes", maxFileSizeBytes)
                    .with("actualSizeBytes", file.getSize());
        }

        String filename = sanitizeFilename(file.getOriginalFilename());
        if (!hasValidFilename(filename, allowedExtensions)) {
            throw AppException.of(FileErrorCode.UNSUPPORTED_FILE_TYPE)
                    .with(FILENAME, filename);
        }

        String contentType = normalizeContentType(file.getContentType());
        if (contentType != null && !allowedContentTypes.contains(contentType)) {
            throw AppException.of(FileErrorCode.UNSUPPORTED_FILE_TYPE)
                    .with("contentType", contentType);
        }

        return filename;
    }

    public static byte[] readBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException _) {
            throw AppException.of(FileErrorCode.FILE_READ_FAILED);
        }
    }

    public static String decodeUtf8(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException _) {
            throw AppException.of(FileErrorCode.FILE_READ_FAILED);
        }
    }

    public static boolean containsNullByte(String text) {
        return text.indexOf('\0') >= 0;
    }

    public static String sanitizeFilename(String originalFilename) {
        if (originalFilename == null || originalFilename.isBlank())
            return "";

        if (containsControlChar(originalFilename))
            throw AppException.of(FileErrorCode.UNSUPPORTED_FILE_TYPE);


        int lastSeparator = Math.max(
                originalFilename.lastIndexOf('/'),
                originalFilename.lastIndexOf('\\')
        );

        String name = lastSeparator >= 0
                ? originalFilename.substring(lastSeparator + 1)
                : originalFilename;
        name = name.trim();

        if (name.isEmpty()) return "";

        if (containsForbiddenFilenameChar(name))
            throw AppException.of(FileErrorCode.UNSUPPORTED_FILE_TYPE)
                    .with(FILENAME, name);

        return name.toLowerCase(Locale.ROOT);
    }

    public static boolean hasValidFilename(String filename, Set<String> allowedExtensions) {
        if (filename.isEmpty()) return false;

        int dotIndex = filename.lastIndexOf('.');
        if (dotIndex <= 0) return false;

        String baseName = filename.substring(0, dotIndex).trim();
        if (baseName.isEmpty() || isOnlyDots(baseName))
            return false;

        String extension = filename.substring(dotIndex);
        return allowedExtensions.contains(extension);
    }

    public static String normalizeContentType(String contentType) {
        if (contentType == null || contentType.isBlank()) {
            return null;
        }
        int semicolonIdx = contentType.indexOf(';');
        String baseType = semicolonIdx >= 0 ? contentType.substring(0, semicolonIdx) : contentType;
        return baseType.trim().toLowerCase(Locale.ROOT);
    }

    public static String sha256Hex(byte[] bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm is unavailable", ex);
        }
    }

    private static boolean containsControlChar(String text) {
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (Character.isISOControl(ch))
                return true;
        }
        return false;
    }

    private static boolean containsForbiddenFilenameChar(String name) {
        for (int i = 0; i < name.length(); i++) {
            if (FORBIDDEN_FILENAME_CHARS.indexOf(name.charAt(i)) >= 0) {
                return true;
            }
        }
        return false;
    }

    private static boolean isOnlyDots(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) != '.') {
                return false;
            }
        }
        return true;
    }
}
