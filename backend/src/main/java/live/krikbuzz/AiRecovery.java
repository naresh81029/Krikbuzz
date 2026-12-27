package live.krikbuzz;

import java.time.Instant;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class AiRecovery {
    private final Balls balls;
    private final MatchAi ai;

    AiRecovery(Balls balls, MatchAi ai) {
        this.balls = balls;
        this.ai = ai;
    }

    @Scheduled(fixedDelay = 10000, initialDelay = 10000)
    void recover() {
        var cutoff = Instant.now().minusSeconds(30);
        var page = PageRequest.of(0, 20);
        for (Ball ball : balls.missingCommentary(cutoff, page)) {
            ai.comment(new MatchService.Delivered(ball.view()));
        }
        for (Ball ball : balls.missingSummaries(cutoff, page)) {
            ai.recoverSummary(ball.view());
        }
    }
}
