package live.krikbuzz;

import java.util.List;
import jakarta.persistence.*;

@Entity
@Table(name = "innings_summaries")
class InningsSummary {
    @Id Integer innings;
    @Column(nullable = false) String firstHighlight;
    @Column(nullable = false) String secondHighlight;
    @Column(nullable = false) String thirdHighlight;

    protected InningsSummary() {}

    InningsSummary(int innings, List<String> highlights) {
        this.innings = innings;
        firstHighlight = highlights.get(0);
        secondHighlight = highlights.get(1);
        thirdHighlight = highlights.get(2);
    }

    record View(String type, int innings, List<String> highlights) {}

    View view() {
        return new View("innings_summary", innings, List.of(firstHighlight, secondHighlight, thirdHighlight));
    }
}
