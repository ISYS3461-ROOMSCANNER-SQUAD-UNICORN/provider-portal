package com.roomscanner.provider.platform;

import java.net.URI;

/** Shared connection target. A missing real URL is allowed until a CP client is used. */
public class CpConnection {
    private final boolean mockEnabled;
    private final URI baseUrl;

    public CpConnection(boolean mockEnabled, URI baseUrl) {
        this.mockEnabled = mockEnabled;
        this.baseUrl = baseUrl;
    }

    public boolean mockEnabled() { return mockEnabled; }
    public URI baseUrl() { return baseUrl; }
    public boolean configured() { return baseUrl != null; }

    public URI requireBaseUrl() {
        if (!configured()) throw new IllegalStateException("Set CP_BASE_URL before calling the real Customer Portal");
        return baseUrl;
    }
}
