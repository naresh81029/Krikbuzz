package live.krikbuzz;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class CricketRulesTest {
    private static final CricketRules.Delivery WIDE = new CricketRules.Delivery("WIDE", 1, 0, false, false);
    private static final CricketRules.Delivery SINGLE = new CricketRules.Delivery("SINGLE", 1, 1, true, false);
    private static final CricketRules.Delivery WICKET = new CricketRules.Delivery("WICKET", 0, 0, true, true);

    @Test void extrasScoreWithoutAddingLegalBalls() {
        var state = new MatchState("demo");
        Ball wide = CricketRules.apply(state, WIDE);
        assertThat(wide.view().overs()).isEqualTo("0.0");
        assertThat(wide.runs).isEqualTo(1);
        assertThat(wide.batterRuns).isZero();
        Ball single = CricketRules.apply(state, SINGLE);
        assertThat(single.seq).isEqualTo(2);
        assertThat(single.view().overs()).isEqualTo("0.1");
        assertThat(single.view().runRate()).isEqualTo(12);
        assertThat(state.striker).isEqualTo(1);
    }

    @Test void closesAnOverAfterSixLegalBallsAndResetsOverTotal() {
        var state = new MatchState("demo");
        CricketRules.apply(state, WIDE);
        for (int n = 0; n < 5; n++) CricketRules.apply(state, SINGLE);
        Ball end = CricketRules.apply(state, SINGLE);
        assertThat(end.overComplete).isTrue();
        assertThat(end.overRuns).isEqualTo(7);
        assertThat(end.view().overs()).isEqualTo("1.0");
        assertThat(state.overRuns).isZero();
        assertThat(CricketRules.apply(state, SINGLE).over).isEqualTo(2);
    }

    @Test void allOutStartsAnotherInningsWithoutResettingSequence() {
        var state = new MatchState("demo");
        for (int n = 0; n < 9; n++) CricketRules.apply(state, WICKET);
        Ball allOut = CricketRules.apply(state, WICKET);
        assertThat(allOut.inningsComplete).isTrue();
        assertThat(allOut.wickets).isEqualTo(10);
        Ball next = CricketRules.apply(state, SINGLE);
        assertThat(next.innings).isEqualTo(2);
        assertThat(next.seq).isEqualTo(11);
        assertThat(next.wickets).isZero();
    }

    @Test void bucketsUseInclusiveBoundariesAndAwardAdjacentPoints() {
        assertThat(CricketRules.bucket(5)).isZero();
        assertThat(CricketRules.bucket(6)).isEqualTo(1);
        assertThat(CricketRules.bucket(10)).isEqualTo(1);
        assertThat(CricketRules.bucket(11)).isEqualTo(2);
        assertThat(CricketRules.points(1, 1)).isEqualTo(10);
        assertThat(CricketRules.points(2, 1)).isEqualTo(3);
        assertThat(CricketRules.points(0, 2)).isZero();
    }
}
