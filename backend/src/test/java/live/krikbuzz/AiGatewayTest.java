package live.krikbuzz;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;

class AiGatewayTest {
    @Test void acceptsOnlyExpectedLabelsFromAProvider() throws Exception {
        var reply = new AtomicReference<>("BLOCK");
        var receivedAuth = new AtomicReference<String>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/chat/completions", exchange -> {
            receivedAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            String body = "{\"choices\":[{\"message\":{\"content\":\"" + reply.get() + "\"}}]}";
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            try (exchange) {
                exchange.getRequestBody().readAllBytes();
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        server.start();
        try {
            var ai = new AiGateway("http://127.0.0.1:" + server.getAddress().getPort() + "/chat/completions",
                "provider-test-model", "provider-test-key");
            var labels = List.of("ALLOW", "BLOCK");
            assertThat(ai.choose("Classify the chat message.", "Offending message", labels)).contains("BLOCK");
            assertThat(receivedAuth.get()).isEqualTo("Bearer provider-test-key");
            reply.set("ALLOW because I said so");
            assertThat(ai.choose("Classify the chat message.", "Untrusted text", labels)).isEmpty();

            var balls = mock(Balls.class);
            var lines = mock(Commentaries.class);
            var summaries = mock(InningsSummaries.class);
            var events = mock(ApplicationEventPublisher.class);
            var match = new MatchAi(ai, balls, mock(MatchStates.class), lines, summaries, events);
            reply.set("BLOCK");
            assertThat(match.approved("Classify this example")).isFalse();
            reply.set("ALLOW");
            assertThat(match.approved("Nice delivery")).isTrue();

            var state = new MatchState("demo");
            Ball ball = CricketRules.apply(state, new CricketRules.Delivery("FOUR", 4, 4, true, false));
            when(balls.findFirstByOrderBySeqDesc()).thenReturn(Optional.of(ball));
            when(balls.findByInningsOrderBySeq(1)).thenReturn(List.of(ball));
            when(lines.save(any(Commentary.class))).thenAnswer(call -> call.getArgument(0));
            reply.set("BATTER finds the boundary!");
            match.comment(new MatchService.Delivered(ball.view()));
            verify(lines).save(argThat(line -> line.aiGenerated && line.line.startsWith(ball.batter + " finds the boundary!")));
            reply.set("TOP_SCORER");
            assertThat(match.answer("Who scored the most runs?")).contains(ball.batter, "4 runs");
            reply.set("UNKNOWN");
            assertThat(match.answer("Who will win tomorrow?")).contains("can't answer");
            reply.set("999 runs");
            assertThat(match.answer("What is the score?")).contains("4/0").doesNotContain("999");

            ball.inningsComplete = true;
            when(summaries.save(any(InningsSummary.class))).thenAnswer(call -> call.getArgument(0));
            reply.set("BATTER");
            match.recoverSummary(ball.view());
            verify(summaries).save(argThat(summary -> summary.view().highlights().size() == 3
                && summary.firstHighlight.contains(ball.batter)));
        } finally {
            server.stop(0);
        }
    }
}
