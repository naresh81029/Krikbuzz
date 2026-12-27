package live.krikbuzz;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named = "RUN_GEMINI_TESTS", matches = "true")
class GeminiLiveTest {
    @Test void verifiesRealProviderWithSyntheticMatchData() throws Exception {
        Properties config = new Properties();
        try (var file = Files.newBufferedReader(Path.of(".ai.properties"))) {
            config.load(file);
        }
        var ai = new AiGateway(config.getProperty("AI_URL"), config.getProperty("AI_MODEL"),
            config.getProperty("AI_API_KEY")) {
            @Override Optional<String> compose(String instruction, String input) {
                var result = super.compose(instruction, input);
                System.out.println("Synthetic commentary draft: " + result.orElse("Unavailable"));
                return result;
            }
        };
        var balls = mock(Balls.class);
        var state = new MatchState("demo");
        var six = new CricketRules.Delivery("SIX", 6, 6, true, false);
        var first = CricketRules.apply(state, six);
        var second = CricketRules.apply(state, six);
        when(balls.findFirstByOrderBySeqDesc()).thenReturn(Optional.of(second));
        when(balls.findByInningsOrderBySeq(1)).thenReturn(List.of(first, second));
        var questions = new MatchQuestions(ai, balls, mock(MatchStates.class));
        var checks = new org.assertj.core.api.SoftAssertions();
        checks.assertThat(questions.answer("Abhi kitne run hue hain?")).contains("12/0");
        checks.assertThat(questions.answer("Which batsman is performing best today?")).contains("Arjun Rao", "12 runs");
        checks.assertThat(questions.answer("अब तक कितने छक्के लगे हैं?")).contains("Sixes this innings: 2");
        checks.assertThat(questions.answer("Who bowled the fastest delivery?")).contains("can't answer");
        checks.assertThat(ChatModeration.approved(ai, "Killer shot! Kya batting hai!")).isTrue();
        checks.assertThat(ChatModeration.approved(ai, "Tu ek ch.u.t.i.y.a hai, nikal yahan se")).isFalse();
        checks.assertThat(ChatModeration.approved(ai, "तुझे मैदान के बाहर जान से मार दूंगा")).isFalse();
        var a = BallCommentary.generate(ai, first.view());
        var b = BallCommentary.generate(ai, second.view());
        checks.assertThat(a.aiGenerated).as(a.line).isTrue();
        checks.assertThat(b.aiGenerated).as(b.line).isTrue();
        checks.assertThat(a.line.split(" · ")[0]).isNotEqualTo(b.line.split(" · ")[0]);
        checks.assertAll();
    }
}
