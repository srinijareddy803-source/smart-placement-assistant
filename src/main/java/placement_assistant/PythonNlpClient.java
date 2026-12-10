package placement_assistant;

import java.net.http.HttpClient;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class PythonNlpClient {
    private final RestClient restClient;

    @Autowired
    public PythonNlpClient(PythonNlpProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(properties.connectTimeout()).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.readTimeout());
        this.restClient = RestClient.builder()
                .baseUrl(properties.baseUrl())
                .requestFactory(requestFactory)
                .build();
    }

    PythonNlpClient(RestClient restClient) {
        this.restClient = restClient;
    }

    public Optional<PythonNlpResponse> analyze(String resumeText) {
        if (resumeText == null || resumeText.isBlank() || resumeText.length() > 100_000) {
            return Optional.empty();
        }
        try {
            PythonNlpResponse response = restClient.post()
                    .uri("/v1/resume/analyze")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new PythonNlpRequest(resumeText))
                    .retrieve()
                    .body(PythonNlpResponse.class);
            if (!isValid(response)) {
                return Optional.empty();
            }
            return Optional.of(response);
        } catch (RestClientException | IllegalArgumentException exception) {
            // Never include request/response content or exception messages: they may contain resume text.
            return Optional.empty();
        }
    }

    private boolean isValid(PythonNlpResponse response) {
        return response != null
                && "1.0".equals(response.schema_version())
                && "ok".equals(response.status())
                && response.sections() != null
                && response.identified_skills() != null
                && response.identified_skills().stream().allMatch(skill -> skill != null
                    && skill.name() != null && !skill.name().isBlank()
                    && skill.occurrence_count() >= 1
                    && ("technical".equals(skill.category()) || "soft".equals(skill.category()))
                    && "spacy_phrase_matcher".equals(skill.match_method()));
    }
}
