package live.krikbuzz;

import java.util.concurrent.ThreadLocalRandom;

final class CricketRules {
    static final int OVERS = 5;
    static final String[] TEAMS = {"Mumbai Falcons", "Chennai Comets"};
    static final String[][] PLAYERS = {
        {"Arjun Rao", "Kabir Shah", "Dev Mehta", "Rohan Sen", "Aditya Roy", "Aman Joshi",
            "Vihaan Das", "Ishaan Patel", "Neil Sethi", "Kunal Singh", "Raj Verma"},
        {"Nikhil Iyer", "Surya Nair", "Vikram Raj", "Hari Krishnan", "Ravi Balan", "Sahil Menon",
            "Aravind Kumar", "Manu Pillai", "Kiran Thomas", "Naveen Reddy", "Akash Bose"}
    };

    record Delivery(String label, int runs, int batterRuns, boolean legal, boolean wicket) {}

    static Delivery sample() {
        int draw = ThreadLocalRandom.current().nextInt(100);
        if (draw < 5) return new Delivery("WIDE", 1, 0, false, false);
        if (draw < 8) return new Delivery("NO BALL", 1, 0, false, false);
        if (draw < 15) return new Delivery("WICKET", 0, 0, true, true);
        if (draw < 38) return new Delivery("DOT", 0, 0, true, false);
        if (draw < 66) return new Delivery("SINGLE", 1, 1, true, false);
        if (draw < 76) return new Delivery("TWO", 2, 2, true, false);
        if (draw < 82) return new Delivery("THREE", 3, 3, true, false);
        if (draw < 94) return new Delivery("FOUR", 4, 4, true, false);
        return new Delivery("SIX", 6, 6, true, false);
    }

    static Ball apply(MatchState state, Delivery delivery) {
        Ball ball = new Ball();
        ball.seq = ++state.lastSeq;
        ball.innings = state.innings;
        ball.over = state.legalBalls / 6 + 1;
        int team = (state.innings - 1) % TEAMS.length;
        ball.batter = PLAYERS[team][state.striker];
        ball.battingTeam = TEAMS[team];
        ball.outcome = delivery.label();
        ball.deliveryRuns = delivery.runs();
        ball.batterRuns = delivery.batterRuns();
        ball.legal = delivery.legal();
        ball.wicket = delivery.wicket();

        state.overStarted = true;
        state.runs += delivery.runs();
        state.overRuns += delivery.runs();
        if (delivery.legal()) state.legalBalls++;
        if (delivery.wicket()) {
            state.wickets++;
            state.striker = state.nextBatter++;
        }
        if (delivery.batterRuns() % 2 == 1) rotate(state);

        ball.runs = state.runs;
        ball.wickets = state.wickets;
        ball.legalBalls = state.legalBalls;
        ball.overRuns = state.overRuns;
        ball.overComplete = delivery.legal() && state.legalBalls % 6 == 0;
        ball.inningsComplete = state.legalBalls == OVERS * 6 || state.wickets == 10;
        if (ball.overComplete) {
            state.overRuns = 0;
            state.overStarted = false;
            rotate(state);
        }
        if (ball.inningsComplete) state.nextInnings();
        return ball;
    }

    private static void rotate(MatchState state) {
        int previous = state.striker;
        state.striker = state.partner;
        state.partner = previous;
    }

    static String overs(int legalBalls) { return legalBalls / 6 + "." + legalBalls % 6; }

    static double runRate(int runs, int legalBalls) {
        if (legalBalls == 0) return 0;
        return Math.round(runs * 600.0 / legalBalls) / 100.0;
    }

    static int bucket(int runs) {
        if (runs <= 5) return 0;
        if (runs <= 10) return 1;
        return 2;
    }

    static int points(int predicted, int actual) {
        return switch (Math.abs(predicted - actual)) {
            case 0 -> 10;
            case 1 -> 3;
            default -> 0;
        };
    }
}
