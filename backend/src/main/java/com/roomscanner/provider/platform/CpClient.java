package com.roomscanner.provider.platform;

/**
 * Calls Customer Portal with our signed pass. Paths start after /partner/v1, and values for
 * {placeholders} are URL-encoded. Every failure becomes a {@link CpUnavailableException}.
 */
public interface CpClient {
    <T> T get(String path, Class<T> replyType, Object... pathValues);

    <T> T post(String path, Object body, Class<T> replyType);
}
