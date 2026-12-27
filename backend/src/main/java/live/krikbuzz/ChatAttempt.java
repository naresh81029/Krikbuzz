package live.krikbuzz;

import java.time.Instant;
import jakarta.persistence.*;

@Entity
@Table(name = "chat_attempts", indexes = {
    @Index(columnList = "fan, attempted_at"), @Index(columnList = "attempted_at")
})
class ChatAttempt {
    @Id @GeneratedValue Long id;
    @Column(nullable = false) String fan;
    @Column(name = "attempted_at", nullable = false) Instant attemptedAt;

    protected ChatAttempt() {}

    ChatAttempt(String fan, Instant attemptedAt) {
        this.fan = fan;
        this.attemptedAt = attemptedAt;
    }
}
