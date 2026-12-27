package live.krikbuzz;

import java.security.Principal;
import java.util.List;
import java.util.Map;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@Validated
class Api {
    record Signup(@NotBlank @Email @Size(max = 254) String email,
                  @NotBlank @Size(min = 8, max = 72) String password,
                  @NotBlank @Size(max = 80) String name) {}
    record Login(@NotBlank @Email @Size(max = 254) String email, @NotBlank @Size(max = 72) String password) {}
    record Pick(@Min(1) int innings, @Min(1) int over, @NotBlank String bucket) {}
    record Chat(@NotBlank @Size(max = 500) String text) {}
    record Question(@NotBlank @Size(max = 300) String question) {}

    private final AuthService auth;
    private final MatchService matches;
    private final ChatService chats;
    private final MatchAi ai;
    private final Commentaries commentary;
    private final InningsSummaries summaries;

    Api(AuthService auth, MatchService matches, ChatService chats, MatchAi ai, Commentaries commentary,
        InningsSummaries summaries) {
        this.auth = auth;
        this.matches = matches;
        this.chats = chats;
        this.ai = ai;
        this.commentary = commentary;
        this.summaries = summaries;
    }

    @GetMapping("/health") Map<String, String> health() { return Map.of("status", "ok"); }

    @PostMapping("/auth/signup")
    AuthService.Session signup(@Valid @RequestBody Signup body) {
        return auth.signup(body.email, body.password, body.name);
    }

    @PostMapping("/auth/login")
    AuthService.Session login(@Valid @RequestBody Login body) {
        return auth.login(body.email, body.password);
    }

    @GetMapping("/matches") List<MatchService.MatchView> matches() { return matches.matches(); }

    @GetMapping("/matches/{id}/balls")
    Map<String, List<Ball.BallView>> balls(@PathVariable String id, @RequestParam(defaultValue = "0") long since) {
        return Map.of("balls", matches.replay(id, Math.max(0L, since)));
    }

    @GetMapping("/matches/{id}/predictions")
    Map<String, String> savedPick(@PathVariable String id, @RequestParam int innings,
                                  @RequestParam int over, Principal fan) {
        return Map.of("bucket", matches.savedBucket(id, fan.getName(), innings, over));
    }

    @PostMapping("/matches/{id}/predictions")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, String> predict(@PathVariable String id, @Valid @RequestBody Pick body, Principal fan) {
        matches.predict(id, fan.getName(), body.innings, body.over, body.bucket);
        return Map.of("status", "accepted");
    }

    @GetMapping("/matches/{id}/leaderboard")
    List<Predictions.Rank> leaderboard(@PathVariable String id) { return matches.leaderboard(id); }

    @GetMapping("/matches/{id}/chat")
    List<ChatMessage.View> chat(@PathVariable String id) { return chats.recent(id); }

    @PostMapping("/matches/{id}/chat")
    @ResponseStatus(HttpStatus.CREATED)
    ChatMessage.View chat(@PathVariable String id, @Valid @RequestBody Chat body, Principal fan) {
        return chats.post(id, fan.getName(), body.text);
    }

    @PostMapping("/matches/{id}/ask")
    Map<String, String> ask(@PathVariable String id, @Valid @RequestBody Question body) {
        MatchService.validateMatch(id);
        return Map.of("answer", ai.answer(body.question));
    }

    @PostMapping("/matches/{id}/simulate")
    Ball.BallView simulate(@PathVariable String id) { return matches.simulate(id, false); }

    @GetMapping("/matches/{id}/commentary")
    List<Commentary.View> commentary(@PathVariable String id) {
        MatchService.validateMatch(id);
        return commentary.findTop100ByOrderBySeqDesc().stream().map(Commentary::view).toList();
    }

    @GetMapping("/matches/{id}/summaries")
    List<InningsSummary.View> summary(@PathVariable String id) {
        MatchService.validateMatch(id);
        return summaries.findFirstByOrderByInningsDesc().map(summary -> List.of(summary.view())).orElseGet(List::of);
    }
}
