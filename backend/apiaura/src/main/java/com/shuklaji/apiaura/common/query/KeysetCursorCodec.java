package com.shuklaji.apiaura.common.query;

import com.shuklaji.apiaura.common.exception.BadRequestException;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

/**
 * Stateless, URL-safe encoder/decoder for keyset pagination cursors composed of {@code (createdAt, id)}.
 * Avoids expensive OFFSET scans on deep pages without storing server-side cursor state.
 */
public final class KeysetCursorCodec {

    private static final String DELIMITER = "|";

    private KeysetCursorCodec() {
    }

    public record CursorToken(Instant timestamp, UUID id) {
    }

    public static String encode(Instant timestamp, UUID id) {
        if (timestamp == null || id == null) {
            return null;
        }
        String raw = timestamp.toString() + DELIMITER + id;
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    public static CursorToken decode(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        try {
            byte[] decodedBytes = Base64.getUrlDecoder().decode(cursor.trim());
            String raw = new String(decodedBytes, StandardCharsets.UTF_8);
            int sep = raw.indexOf(DELIMITER);
            if (sep <= 0 || sep >= raw.length() - 1) {
                throw new BadRequestException("Invalid pagination cursor format");
            }
            Instant ts = Instant.parse(raw.substring(0, sep));
            UUID id = UUID.fromString(raw.substring(sep + 1));
            return new CursorToken(ts, id);
        } catch (BadRequestException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BadRequestException("Invalid pagination cursor token");
        }
    }
}
