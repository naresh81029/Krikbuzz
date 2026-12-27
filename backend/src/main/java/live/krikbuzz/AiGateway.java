package live.krikbuzz;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
class AiGateway {
    private final RestClient client;
    private final String url;
    private final String model;
    private final String key;

    AiGateway(@Value("${app.ai-url}") String url, @Value("${app.ai-model}") String model,
              @Value("${app.ai-key}") String key) {
        this.url = url;
        this.model = model;
        this.key = key;
        if (configured() && (model.isBlank() || key.isBlank())) {
            throw new IllegalArgumentException("AI_URL requires AI_MODEL and AI_API_KEY");
        }
        var http = java.net.http.HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
        var requests = new JdkClientHttpRequestFactory(http);
        requests.setReadTimeout(Duration.ofSeconds(10));
        client = RestClient.builder().requestFactory(requests).build();
    }

    boolean configured() { return !url.isBlank(); }

    Optional<String> choose(String instruction, String input, List<String> allowed) {
        return generate(instruction + " Return exactly one of " + allowed, input, 0)
            .map(label -> label.toUpperCase(java.util.Locale.ROOT)).filter(allowed::contains);
    }

    Optional<String> compose(String instruction, String input) {
        return generate(instruction, input, 0.8);
    }

    private Optional<String> generate(String instruction, String input, double temperature) {
        if (!configured()) return Optional.empty();
        try {
            JsonNode response = client.post().uri(URI.create(url)).headers(headers -> headers.setBearerAuth(key))
                .body(Map.of("model", model, "temperature", temperature, "max_tokens", 128,
                    "messages", List.of(
                        Map.of("role", "system", "content", instruction),
                        Map.of("role", "user", "content", input))))
                .retrieve().body(JsonNode.class);
            if (response == null) return Optional.empty();
            String choice = response.path("choices").path(0).path("message").path("content").asText().strip();
            return Optional.of(choice).filter(value -> !value.isBlank());
        } catch (RestClientException e) {
            return Optional.empty();
        }
    }
}
