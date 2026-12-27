package live.krikbuzz;

import java.time.Instant;
import jakarta.persistence.*;

@Entity
@Table(name = "chat_messages")
class ChatMessage {
    @Id @GeneratedValue Long id;
    @Column(nullable = false) String author;
    @Column(nullable = false, length = 500) String body;
    @Column(nullable = false) Instant postedAt;

    protected ChatMessage() {}

    ChatMessage(String author, String body, Instant postedAt) {
        this.author = author;
        this.body = body;
        this.postedAt = postedAt;
    }

    record View(String type, long id, String author, String text, Instant postedAt) {}

    View view() { return new View("chat", id, author, body, postedAt); }
}
