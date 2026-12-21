package com.roomscanner.provider.platform.internal;

import java.net.URI;
import com.roomscanner.provider.platform.CpConnection;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

@Configuration(proxyBeanMethods = false)
class CpConfiguration {
    @Bean
    CpConnection cpConnection(Environment environment,
            @Value("${app.cp.mock-enabled:false}") boolean mockEnabled,
            @Value("${app.cp.base-url:}") String realUrl,
            @Value("${app.cp.mock-base-url:http://127.0.0.1:8091/partner/v1}") String mockUrl) {
        if (mockEnabled && !environment.acceptsProfiles(Profiles.of("local", "test"))) {
            throw new IllegalStateException("Fake CP is allowed only in local or test profiles");
        }
        String selected = mockEnabled ? mockUrl : realUrl;
        if (selected.isBlank()) {
            if (mockEnabled) throw new IllegalArgumentException("Fake CP needs a mock base URL");
            return new CpConnection(false, null);
        }
        URI uri = URI.create(selected);
        if (!uri.isAbsolute() || uri.getHost() == null || !java.util.Set.of("http", "https").contains(uri.getScheme())
                || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
                || !"/partner/v1".equals(uri.getPath())) {
            throw new IllegalArgumentException("CP URL must be an HTTP(S) base URL ending in /partner/v1");
        }
        return new CpConnection(mockEnabled, uri);
    }
}
