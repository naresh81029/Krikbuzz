package live.krikbuzz;

import jakarta.persistence.*;

@Entity
@Table(name = "match_state")
class MatchState {
    @Id String id;
    long lastSeq;
    int innings = 1;
    int runs;
    int wickets;
    int legalBalls;
    int overRuns;
    boolean overStarted;
    int striker;
    int partner = 1;
    int nextBatter = 2;
    long lastDeliveryAt;

    protected MatchState() {}

    MatchState(String id) { this.id = id; }

    void nextInnings() {
        innings++;
        runs = wickets = legalBalls = overRuns = striker = 0;
        overStarted = false;
        partner = 1;
        nextBatter = 2;
    }
}
