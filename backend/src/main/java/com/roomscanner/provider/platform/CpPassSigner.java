package com.roomscanner.provider.platform;

/** For callers that can't use {@link CpClient}: signs a new one-minute pass. Sign one per request. */
public interface CpPassSigner {
    /** Returns the pass for "Authorization: Bearer". Throws IllegalStateException when PP_PRIVATE_KEY is not set. */
    String sign();
}
