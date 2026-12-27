package live.krikbuzz;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.ArrayList;
import java.util.concurrent.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=${TEST_DB_URL:jdbc:h2:mem:contracts;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
    "spring.datasource.username=${TEST_DB_USER:sa}",
    "spring.datasource.password=${TEST_DB_PASSWORD:}",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "app.simulation=false",
    "app.redis-enabled=false",
    "app.jwt-secret=contract-test-key-minimum-length-only",
    "app.admin-email=admin@example.test",
    "app.admin-password=ContractAdmin123!",
    "app.ai-url="
})
@AutoConfigureMockMvc
class ApiContractTest {
    private static final String MATCH = "/api/matches/demo";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean AiGateway ai;
    @LocalServerPort int port;

    @Test void restContractsAndFiftyNativeWebSockets() throws Exception {
        mvc.perform(get("/api/health")).andExpect(status().isOk())
            .andExpect(content().json("{\"status\":\"ok\"}",
                org.springframework.test.json.JsonCompareMode.STRICT));
        mvc.perform(get("/api/matches")).andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value("demo"));

        String signup = """
            {"name":"Test Fan","email":"fan@example.test","password":"FansOnly123!"}
            """;
        String fan = token(postJson("/api/auth/signup", signup, null)
            .andExpect(status().isOk()).andExpect(jsonPath("$.user.role").value("fan")));
        postJson("/api/auth/signup", signup, null).andExpect(status().isConflict());
        postJson("/api/auth/login", "{\"email\":\"fan@example.test\",\"password\":\"wrong\"}", null)
            .andExpect(status().isUnauthorized());
        String admin = token(postJson("/api/auth/login",
            "{\"email\":\"admin@example.test\",\"password\":\"ContractAdmin123!\"}", null)
            .andExpect(status().isOk()).andExpect(jsonPath("$.user.role").value("admin")));

        postJson(MATCH + "/simulate", "{}", null).andExpect(status().isUnauthorized());
        postJson(MATCH + "/simulate", "{}", fan).andExpect(status().isForbidden());
        String pick = "{\"innings\":1,\"over\":1,\"bucket\":\"0-5\"}";
        postJson(MATCH + "/predictions", pick, null).andExpect(status().isUnauthorized());
        postJson(MATCH + "/predictions", pick, fan).andExpect(status().isCreated());
        mvc.perform(get(MATCH + "/predictions?innings=1&over=1")).andExpect(status().isUnauthorized());
        mvc.perform(get(MATCH + "/predictions?innings=1&over=1").header("Authorization", "Bearer " + fan))
            .andExpect(status().isOk()).andExpect(jsonPath("$.bucket").value("0-5"));
        mvc.perform(get(MATCH + "/predictions?innings=1&over=1").header("Authorization", "Bearer " + admin))
            .andExpect(status().isOk()).andExpect(jsonPath("$.bucket").value(""));
        postJson(MATCH + "/predictions", pick, fan).andExpect(status().isConflict());
        simulate(admin, 1);
        postJson(MATCH + "/predictions", "{\"innings\":1,\"over\":1,\"bucket\":\"11+\"}", fan)
            .andExpect(status().isConflict());
        simulate(admin, 2);
        mvc.perform(get(MATCH + "/balls?since=1")).andExpect(status().isOk())
            .andExpect(jsonPath("$.balls.length()").value(1)).andExpect(jsonPath("$.balls[0].seq").value(2));

        var client = HttpClient.newHttpClient();
        var listeners = new ArrayList<BallListener>();
        var connections = new ArrayList<CompletableFuture<WebSocket>>();
        try {
            for (int i = 0; i < 50; i++) {
                var listener = new BallListener();
                listeners.add(listener);
                connections.add(client.newWebSocketBuilder().buildAsync(
                    URI.create("ws://localhost:" + port + "/ws?matchId=demo&since=1"), listener));
            }
            CompletableFuture.allOf(connections.toArray(CompletableFuture[]::new)).get(15, TimeUnit.SECONDS);
            for (BallListener listener : listeners) assertThat(listener.take()).isEqualTo(2);
            JsonNode ball = null;
            var started = new CountDownLatch(1);
            var release = new CountDownLatch(1);
            doAnswer(call -> {
                started.countDown();
                release.await(5, TimeUnit.SECONDS);
                return java.util.Optional.empty();
            }).when(ai).compose(anyString(), contains("seq=3,"));
            for (int seq = 3; seq <= 5; seq++) {
                long start = System.nanoTime();
                ball = simulate(admin, seq);
                for (BallListener listener : listeners) assertThat(listener.take()).isEqualTo(seq);
                assertThat(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)).isLessThan(1000);
            }
            assertThat(started.await(2, TimeUnit.SECONDS)).isTrue();
            assertThat(listeners.get(0).commentary).isEmpty();
            release.countDown();
            assertThat(listeners.get(0).commentary.poll(5, TimeUnit.SECONDS)).isNotBlank();
            connections.get(0).join().abort();
            while (!ball.path("overComplete").asBoolean()) ball = simulate(admin, ball.path("seq").asInt() + 1);
            int expected = CricketRules.points(0, CricketRules.bucket(ball.path("overRuns").asInt()));
            mvc.perform(get(MATCH + "/leaderboard")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].points").value(expected));

            var reconnected = new BallListener();
            connections.add(client.newWebSocketBuilder().buildAsync(
                URI.create("ws://localhost:" + port + "/ws?matchId=demo&since=5"), reconnected));
            connections.get(connections.size() - 1).get(5, TimeUnit.SECONDS);
            ball = simulate(admin, ball.path("seq").asInt() + 1);
            for (int seq = 6; seq <= ball.path("seq").asInt(); seq++) {
                assertThat(reconnected.take()).isEqualTo(seq);
            }
            postJson(MATCH + "/chat", "{\"text\":\"Great ball!\"}", fan).andExpect(status().isCreated());
            assertThat(reconnected.chat.poll(5, TimeUnit.SECONDS)).isEqualTo("Great ball!");
            postJson(MATCH + "/chat", "{\"text\":\"You are an idiot\"}", fan)
                .andExpect(status().isUnprocessableEntity());
            doReturn(true).when(ai).configured();
            doReturn(java.util.Optional.of("BLOCK")).when(ai).choose(anyString(), eq("Disguised harassment"), anyList());
            doReturn(java.util.Optional.empty()).when(ai).choose(anyString(), eq("Ambiguous"), anyList());
            doReturn(java.util.Optional.of("ALLOW")).when(ai).choose(anyString(), eq("Good over"), anyList());
            postJson(MATCH + "/chat", "{\"text\":\"Disguised harassment\"}", fan)
                .andExpect(status().isUnprocessableEntity());
            postJson(MATCH + "/chat", "{\"text\":\"Ambiguous\"}", fan).andExpect(status().isServiceUnavailable());
            postJson(MATCH + "/chat", "{\"text\":\"Good over\"}", fan).andExpect(status().isCreated());
            assertThat(reconnected.chat.poll(5, TimeUnit.SECONDS)).isEqualTo("Good over");
            mvc.perform(get(MATCH + "/chat")).andExpect(jsonPath("$.length()").value(2));
            postJson(MATCH + "/chat", "{\"text\":\"Another message\"}", fan).andExpect(status().isTooManyRequests());
            doReturn(false).when(ai).configured();
            postJson(MATCH + "/ask", "{\"question\":\"wHO IS BATTING?\"}", null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.answer").value(
                    org.hamcrest.Matchers.containsString("on strike,")));
            postJson(MATCH + "/ask", "{\"question\":\"Who is the top scorer?\"}", null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.answer").value(
                    org.hamcrest.Matchers.containsString("in innings 1 with")));
            mvc.perform(get(MATCH + "/push")).andExpect(status().isOk())
                .andExpect(jsonPath("$.publicKey").isString());
            postJson(MATCH + "/push", "{}", null).andExpect(status().isUnauthorized());
            postJson(MATCH + "/push", "{}", fan).andExpect(status().isBadRequest());
            postJson(MATCH + "/push/test", "{}", null).andExpect(status().isUnauthorized());
            postJson(MATCH + "/push/test", "{}", fan).andExpect(status().isBadRequest());
            postJson(MATCH + "/ask", "{\"question\":\"Predict tomorrow's weather\"}", null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.answer")
                    .value("I can't answer that from the stored match data."));
        } finally {
            for (var connection : connections) connection.thenAccept(WebSocket::abort);
        }
    }

    private JsonNode simulate(String admin, int expectedSequence) throws Exception {
        return json.readTree(postJson(MATCH + "/simulate", "{}", admin)
            .andExpect(status().isOk()).andExpect(jsonPath("$.type").value("ball"))
            .andExpect(jsonPath("$.seq").value(expectedSequence))
            .andReturn().getResponse().getContentAsString());
    }

    private String token(ResultActions result) throws Exception {
        return json.readTree(result.andExpect(jsonPath("$.token").isString())
            .andReturn().getResponse().getContentAsString()).path("token").asText();
    }

    private ResultActions postJson(String path, String body, String token) throws Exception {
        var request = post(path).contentType(MediaType.APPLICATION_JSON).content(body);
        if (token != null) request.header("Authorization", "Bearer " + token);
        return mvc.perform(request);
    }

    private final class BallListener implements WebSocket.Listener {
        private final BlockingQueue<Integer> balls = new LinkedBlockingQueue<>();
        private final BlockingQueue<String> chat = new LinkedBlockingQueue<>();
        private final BlockingQueue<String> commentary = new LinkedBlockingQueue<>();
        private final StringBuilder fragments = new StringBuilder();

        @Override public CompletionStage<?> onText(WebSocket socket, CharSequence data, boolean last) {
            fragments.append(data);
            if (last) {
                try {
                    JsonNode event = json.readTree(fragments.toString());
                    if (event.path("type").asText().equals("ball")) balls.add(event.path("seq").asInt());
                    if (event.path("type").asText().equals("chat")) chat.add(event.path("text").asText());
                    if (event.path("type").asText().equals("commentary") && event.path("seq").asInt() == 3) {
                        commentary.add(event.path("text").asText());
                    }
                } catch (Exception error) {
                    throw new IllegalStateException(error);
                }
                fragments.setLength(0);
            }
            socket.request(1);
            return CompletableFuture.completedFuture(null);
        }

        Integer take() throws InterruptedException {
            return balls.poll(5, TimeUnit.SECONDS);
        }
    }
}
