package placement_assistant;

import java.time.Duration;
import java.net.URI;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.nlp")
public record PythonNlpProperties(String baseUrl, Duration connectTimeout, Duration readTimeout) {
    public PythonNlpProperties {
        baseUrl = baseUrl == null || baseUrl.isBlank() ? "http://127.0.0.1:8001" : baseUrl;
        String host = URI.create(baseUrl).getHost();
        if (!"http".equalsIgnoreCase(URI.create(baseUrl).getScheme())
                || !("127.0.0.1".equals(host) || "localhost".equalsIgnoreCase(host) || "::1".equals(host))) {
            throw new IllegalArgumentException("NLP service must use a local loopback HTTP address");
        }
        connectTimeout = connectTimeout == null ? Duration.ofSeconds(1) : connectTimeout;
        readTimeout = readTimeout == null ? Duration.ofSeconds(3) : readTimeout;
        if (connectTimeout.isNegative() || connectTimeout.isZero()
                || readTimeout.isNegative() || readTimeout.isZero()) {
            throw new IllegalArgumentException("NLP service timeouts must be positive");
        }
    }
}
