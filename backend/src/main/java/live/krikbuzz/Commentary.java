package live.krikbuzz;

import jakarta.persistence.*;

@Entity
@Table(name = "commentary")
class Commentary {
    @Id Long seq;
    @Column(nullable = false) String line;
    Boolean aiGenerated;

    protected Commentary() {}

    Commentary(long seq, String line, boolean aiGenerated) {
        this.seq = seq;
        this.line = line;
        this.aiGenerated = aiGenerated;
    }

    record View(String type, long seq, String text, Boolean aiGenerated) {}

    View view() { return new View("commentary", seq, line, aiGenerated); }
}
