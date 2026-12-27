package live.krikbuzz;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "balls", indexes = @Index(name = "balls_innings_seq", columnList = "innings, seq"))
class Ball {
    @Id long seq;
    int innings;
    @Column(name = "over_number")
    int over;
    int deliveryRuns;
    int batterRuns;
    String batter;
    String battingTeam;
    String outcome;
    boolean legal;
    boolean wicket;
    int runs;
    int wickets;
    int legalBalls;
    int overRuns;
    boolean overComplete;
    boolean inningsComplete;
    Instant recordedAt;

    protected Ball() {}

    BallView view() {
        return new BallView("ball", seq, innings, over, deliveryRuns, batterRuns, batter,
            battingTeam, outcome, legal, wicket, runs, wickets, CricketRules.overs(legalBalls),
            CricketRules.runRate(runs, legalBalls), overRuns, overComplete, inningsComplete);
    }

    record BallView(String type, long seq, int innings, int over, int deliveryRuns,
                    int batterRuns, String batter, String battingTeam, String outcome,
                    boolean legal, boolean wicket, int runs, int wickets, String overs,
                    double runRate, int overRuns, boolean overComplete, boolean inningsComplete) {}
}
