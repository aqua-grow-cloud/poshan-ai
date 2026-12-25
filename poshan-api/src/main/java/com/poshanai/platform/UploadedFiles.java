package com.poshanai.platform;

import java.util.Arrays;
import java.util.Map;

/** Accepts an uploaded file only when its first bytes match what it claims to be. */
public final class UploadedFiles {

    private static final int MAX_BYTES = 10 * 1024 * 1024;
    private static final Map<String, byte[]> SIGNATURES = Map.of(
            "application/pdf", new byte[] {'%', 'P', 'D', 'F'},
            "image/jpeg", new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF},
            "image/png", new byte[] {(byte) 0x89, 'P', 'N', 'G'});

    private UploadedFiles() {}

    public static void check(String contentType, byte[] content) {
        if (content.length == 0 || content.length > MAX_BYTES) {
            throw new InvalidInputException("A file has to be between 1 byte and 10 MB.");
        }
        byte[] signature = contentType == null ? null : SIGNATURES.get(contentType);
        if (signature == null
                || content.length < signature.length
                || !Arrays.equals(signature, 0, signature.length, content, 0, signature.length)) {
            throw new InvalidInputException("Only PDF, JPEG and PNG files are accepted.");
        }
    }
}
