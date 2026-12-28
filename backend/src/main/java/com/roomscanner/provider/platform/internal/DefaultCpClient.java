package com.roomscanner.provider.platform.internal;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.function.Function;
import com.roomscanner.provider.platform.CpClient;
import com.roomscanner.provider.platform.CpConnection;
import com.roomscanner.provider.platform.CpUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
class DefaultCpClient implements CpClient {
    private static final Logger log = LoggerFactory.getLogger(DefaultCpClient.class);
    // A receptionist is waiting for the page, so give up quickly when CP is down.
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(5);

    private final CpConnection connection;
    private final PpPassSigner passes;
    private final RestClient http;

    DefaultCpClient(CpConnection connection, PpPassSigner passes, RestClient.Builder builder) {
        this.connection = connection;
        this.passes = passes;
        var requests = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1).connectTimeout(CONNECT_TIMEOUT).build());
        requests.setReadTimeout(READ_TIMEOUT);
        this.http = builder.requestFactory(requests).build();
    }

    @Override
    public <T> T get(String path, Class<T> replyType, Object... pathValues) {
        return call(path, replyType, url -> http.get().uri(url, pathValues));
    }

    @Override
    public <T> T post(String path, Object body, Class<T> replyType) {
        return call(path, replyType, url -> http.post().uri(url).body(body));
    }

    private <T> T call(String path, Class<T> replyType,
            Function<String, RestClient.RequestHeadersSpec<?>> request) {
        try {
            T reply = request.apply(connection.requireBaseUrl() + path)
                    .headers(headers -> headers.setBearerAuth(passes.sign()))
                    .retrieve().body(replyType);
            if (reply == null) throw new RestClientException("CP sent an empty reply");
            return reply;
        } catch (RestClientException | IllegalStateException failure) {
            log.warn("Call to CP {} failed: {}", path, failure.getMessage());
            throw new CpUnavailableException(failure);
        }
    }
}
