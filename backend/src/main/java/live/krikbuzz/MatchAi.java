package live.krikbuzz;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

@Service
class MatchAi {
    private final AiGateway ai;
    private final MatchQuestions questions;
    private final Balls balls;
    private final Commentaries commentary;
    private final InningsSummaries summaries;
    private final ApplicationEventPublisher events;
    private final Set<Long> activeLines = ConcurrentHashMap.newKeySet();
    private final Set<Integer> activeSummaries = ConcurrentHashMap.newKeySet();
    MatchAi(AiGateway ai, Balls balls, MatchStates states, Commentaries commentary, InningsSummaries summaries,
            ApplicationEventPublisher events) {
        this.ai = ai;
        this.questions = new MatchQuestions(ai, balls, states);
        this.balls = balls;
        this.commentary = commentary;
        this.summaries = summaries;
        this.events = events;
    }

    @Async("commentaryExecutor")
    @TransactionalEventListener
    public void comment(MatchService.Delivered delivered) {
        var ball = delivered.ball();
        if (!activeLines.add(ball.seq())) return;
        try {
            if (!commentary.existsById(ball.seq())) writeCommentary(ball);
            if (ball.inningsComplete()) writeSummary(ball);
        } finally {
            activeLines.remove(ball.seq());
        }
    }

    @Async("commentaryExecutor")
    public void recoverSummary(Ball.BallView ball) {
        writeSummary(ball);
    }

    private void writeCommentary(Ball.BallView ball) {
        var line = BallCommentary.generate(ai, ball);
        events.publishEvent(commentary.save(line).view());
    }

    private void writeSummary(Ball.BallView ball) {
        if (!activeSummaries.add(ball.innings())) return;
        try {
            if (!summaries.existsById(ball.innings())) summarize(ball);
        } finally {
            activeSummaries.remove(ball.innings());
        }
    }

    private void summarize(Ball.BallView ball) {
        String score = ball.battingTeam() + " finished at " + ball.runs() + "/" + ball.wickets()
            + " in " + ball.overs() + " overs.";
        String topScorer = MatchQuestions.topScorers(balls.findByInningsOrderBySeq(ball.innings()));
        String tempo = "The innings run rate was " + ball.runRate() + " runs per over.";
        var highlights = List.of(score, topScorer, tempo);
        var emphasis = ai.choose("Pick which of these verified innings highlights should lead.",
            highlights.toString(), List.of("SCORE", "BATTER", "TEMPO")).orElse("SCORE");
        if (emphasis.equals("BATTER")) highlights = List.of(topScorer, score, tempo);
        if (emphasis.equals("TEMPO")) highlights = List.of(tempo, score, topScorer);
        events.publishEvent(summaries.save(new InningsSummary(ball.innings(), highlights)).view());
    }

    boolean approved(String text) {
        return ChatModeration.approved(ai, text);
    }

    String answer(String question) {
        return questions.answer(question);
    }
}
