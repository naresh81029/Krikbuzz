package live.krikbuzz;

import java.util.List;
import java.time.Instant;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class MatchService {
    static final String DEMO = "demo";
    private static final List<String> BUCKETS = List.of("0-5", "6-10", "11+");
    private final MatchStates states;
    private final Balls balls;
    private final Predictions predictions;
    private final ApplicationEventPublisher events;

    record Target(int innings, int over) {}
    record MatchView(String id, String name, String status, Ball.BallView score, Target predictionTarget) {}
    record Delivered(Ball.BallView ball) {}

    MatchService(MatchStates states, Balls balls, Predictions predictions, ApplicationEventPublisher events) {
        this.states = states;
        this.balls = balls;
        this.predictions = predictions;
        this.events = events;
    }

    static void validateMatch(String id) {
        if (!DEMO.equals(id)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found");
    }

    @Transactional
    public Ball.BallView simulate(String id, boolean scheduled) {
        validateMatch(id);
        MatchState state = states.lock(id).orElseThrow();
        long now = System.currentTimeMillis();
        if (scheduled && now - state.lastDeliveryAt < 2400) return null;
        state.lastDeliveryAt = now;
        Ball ball = CricketRules.apply(state, CricketRules.sample());
        ball.recordedAt = Instant.ofEpochMilli(now);
        balls.save(ball);
        if (ball.overComplete || ball.inningsComplete) {
            int actual = CricketRules.bucket(ball.overRuns);
            predictions.findByInningsAndOverNumber(ball.innings, ball.over)
                .forEach(pick -> pick.points = CricketRules.points(pick.bucket, actual));
        }
        // An early all-out invalidates a prediction placed for an over that will never start.
        if (ball.inningsComplete && ball.over < CricketRules.OVERS) {
            predictions.findByInningsAndOverNumber(ball.innings, ball.over + 1)
                .forEach(predictions::delete);
        }
        var view = ball.view();
        events.publishEvent(new Delivered(view));
        return view;
    }

    List<Ball.BallView> replay(String id, long since) {
        validateMatch(id);
        return balls.findBySeqGreaterThanOrderBySeq(since).stream().map(Ball::view).toList();
    }

    List<Ball.BallView> batch(long since) {
        return balls.findBySeqGreaterThanOrderBySeq(since, PageRequest.of(0, 100))
            .stream().map(Ball::view).toList();
    }

    @Transactional
    public List<MatchView> matches() {
        MatchState state = states.lock(DEMO).orElseThrow();
        var score = balls.findFirstByOrderBySeqDesc().map(Ball::view).orElse(null);
        return List.of(new MatchView(DEMO, "Mumbai Falcons vs Chennai Comets", "live", score, target(state)));
    }

    List<Predictions.Rank> leaderboard(String id) {
        validateMatch(id);
        return predictions.leaderboard();
    }

    String savedBucket(String id, String fan, int innings, int over) {
        validateMatch(id);
        return predictions.findByFanAndInningsAndOverNumber(fan, innings, over)
            .map(pick -> BUCKETS.get(pick.bucket)).orElse("");
    }

    @Transactional
    public void predict(String id, String fan, int innings, int over, String label) {
        validateMatch(id);
        int bucket = BUCKETS.indexOf(label);
        if (bucket < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid runs bucket");
        MatchState state = states.lock(id).orElseThrow();
        if (!target(state).equals(new Target(innings, over))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Choose the next over before its first delivery");
        }
        if (predictions.existsByFanAndInningsAndOverNumber(fan, innings, over)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Prediction already submitted");
        }
        predictions.save(new Prediction(fan, innings, over, bucket));
    }

    private Target target(MatchState state) {
        int next = state.legalBalls / 6 + 1;
        if (state.overStarted) next++;
        return next > CricketRules.OVERS ? new Target(state.innings + 1, 1) : new Target(state.innings, next);
    }
}
