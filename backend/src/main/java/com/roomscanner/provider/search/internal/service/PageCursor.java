package com.roomscanner.provider.search.internal.service;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import com.roomscanner.provider.search.InvalidCursorException;

/** Hides how we page: CP only sees a text token (D12). */
final class PageCursor {
    private PageCursor() {}

    static String encode(int offset) {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(Integer.toString(offset).getBytes(StandardCharsets.UTF_8));
    }

    static int decode(String cursor) {
        if (cursor == null) return 0;
        try {
            int offset = Integer.parseInt(new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8));
            if (offset < 0) throw new InvalidCursorException();
            return offset;
        } catch (IllegalArgumentException badToken) {
            throw new InvalidCursorException();
        }
    }
}