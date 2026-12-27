package live.krikbuzz;

import java.util.*;
import java.util.regex.Pattern;

final class BallCommentary {
    // Each outcome admits only compatible cricket words. Numeric facts are supplied by Java.
    private record Call(String anchor, String vocabulary, String fallback) {}
    private static final Map<String, Call> CALLS = Map.of(
        "WICKET", new Call("wicket|out|dismissed|departs", "wicket falls goes gone out dismissed departs loses dismissal exits has fallen", "BATTER is out!"),
        "DOT", new Call("dot|no run|no runs", "dot no run runs score unchanged stays faces faced remains", "A dot ball for BATTER."),
        "WIDE", new Call("wide", "wide extra adds added score gifted called faces faced signalled", "Wide with BATTER on strike."),
        "NO BALL", new Call("no ball|no-ball", "no ball extra adds added score called faces faced signalled", "No-ball with BATTER on strike."),
        "SINGLE", new Call("single|one run", "single one run takes taken gets picks picked up adds scores scored rotates", "BATTER takes a single."),
        "TWO", new Call("two|double|pair", "two double pair runs takes taken gets adds scores scored picks picked up", "BATTER picks up two runs."),
        "THREE", new Call("three|triple", "three triple runs takes taken gets adds scores scored picks picked up", "Three runs for BATTER."),
        "FOUR", new Call("four|boundary", "four runs boundary rope finds found scores scored adds hits hit gets reaches sends sent strikes struck", "BATTER finds the boundary for four!"),
        "SIX", new Call("six|maximum", "six runs maximum rope clears cleared scores scored adds hits hit gets boundary over sends sent launches launched smashes smashed strikes struck beyond", "Six runs for BATTER!")
    );
    private static final String COMMON = "a an the on at crease strike with for to from by and as of this that "
        + "ball delivery here there now time it's it is what comes brings that's batter "
        + "off team their side scoreboard total goes plays makes sees just";
    private static final String PROMPT = """
        Write a single punchy English cricket headline of 4 to 8 words for this delivery only.
        Use the exact uppercase token BATTER once instead of the name. Vary wording and rhythm.
        Mention the outcome exactly once. No digits, other names, score, shot direction,
        fielding details, other deliveries, predictions, or markdown. Use only these words:
        """;

    static Commentary generate(AiGateway ai, Ball.BallView ball) {
        Call call = CALLS.get(ball.outcome());
        String vocabulary = COMMON + " " + call.vocabulary();
        String direction = switch ((int) (ball.seq() % 4)) {
            case 1 -> "Lead with BATTER and use an active verb.";
            case 2 -> "Open with the outcome, finish with BATTER.";
            case 3 -> "Use an exclamation and put BATTER in the middle.";
            default -> "Write a compact, understated call.";
        };
        var draft = ai.compose(direction + "\n" + PROMPT + vocabulary, ball.toString())
            .filter(text -> valid(text, call, vocabulary));
        String line = draft.orElse(call.fallback()).replace("BATTER", ball.batter());
        if (!line.matches(".*[.!]$")) line += ".";
        // Add a different verified detail as the over progresses, even if the model repeats a phrase.
        String score = ball.runs() + "/" + ball.wickets();
        String detail = switch ((int) (ball.seq() % 4)) {
            case 1 -> ball.battingTeam() + " are " + score;
            case 2 -> ball.overRuns() + (ball.overRuns() == 1 ? " run" : " runs") + " from over " + ball.over();
            case 3 -> score + " after " + ball.overs() + " overs";
            default -> "Innings " + ball.innings() + ", " + ball.battingTeam() + " " + score;
        };
        String verified = line + " " + detail + ". · #" + ball.seq();
        return new Commentary(ball.seq(), verified, draft.isPresent());
    }

    private static boolean valid(String text, Call call, String vocabulary) {
        if (!text.matches("[A-Za-z ,.!'’—:-]{5,120}") || !text.matches(".*\\bBATTER\\b.*")
                || text.toLowerCase(Locale.ROOT).split("\\bbatter\\b", -1).length != 2) return false;
        String lower = text.toLowerCase(Locale.ROOT).replace('’', '\'');
        var words = new HashSet<>(Arrays.asList(vocabulary.split(" ")));
        for (String word : lower.split("[^a-z']+")) {
            if (!word.isEmpty() && !words.contains(word)) return false;
        }
        var anchor = Pattern.compile("\\b(" + call.anchor() + ")\\b").matcher(lower);
        return anchor.find();
    }
}
