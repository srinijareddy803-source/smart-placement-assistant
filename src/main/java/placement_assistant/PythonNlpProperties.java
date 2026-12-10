package placement_assistant;

import java.time.Duration;
import java.net.URI;
import java.util.Locale;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.nlp")
public record PythonNlpProperties(String baseUrl, Duration connectTimeout, Duration readTimeout) {
    private static final String RAILWAY_PRIVATE_SUFFIX = ".railway.internal";

    public PythonNlpProperties {
        baseUrl = baseUrl == null || baseUrl.isBlank() ? "http://127.0.0.1:8001" : baseUrl;
        URI uri = URI.create(baseUrl);
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        boolean localLoopback = "127.0.0.1".equals(host)
                || "localhost".equals(host)
                || "::1".equals(host)
                || "[::1]".equals(host);
        boolean railwayPrivateHost = host.endsWith(RAILWAY_PRIVATE_SUFFIX)
                && host.length() > RAILWAY_PRIVATE_SUFFIX.length()
                && uri.getPort() > 0;
        if (!"http".equalsIgnoreCase(uri.getScheme())
                || !(localLoopback || railwayPrivateHost)
                || uri.getRawUserInfo() != null
                || uri.getRawQuery() != null
                || uri.getRawFragment() != null) {
            throw new IllegalArgumentException(
                    "NLP service must use local loopback or a Railway private hostname over HTTP");
        }
        connectTimeout = connectTimeout == null ? Duration.ofSeconds(1) : connectTimeout;
        readTimeout = readTimeout == null ? Duration.ofSeconds(3) : readTimeout;
        if (connectTimeout.isNegative() || connectTimeout.isZero()
                || readTimeout.isNegative() || readTimeout.isZero()) {
            throw new IllegalArgumentException("NLP service timeouts must be positive");
        }
    }
}
