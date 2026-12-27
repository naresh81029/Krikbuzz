package live.krikbuzz;

import jakarta.persistence.*;
import org.springframework.data.jpa.repository.JpaRepository;

@Entity
@Table(name = "wicket_subscriptions")
class WicketSubscription {
    @Id @Column(length = 1800) String endpoint;
    String publicKey;
    String authSecret;

    protected WicketSubscription() {}

    WicketSubscription(String endpoint, String publicKey, String authSecret) {
        this.endpoint = endpoint;
        this.publicKey = publicKey;
        this.authSecret = authSecret;
    }
}

interface WicketSubscriptions extends JpaRepository<WicketSubscription, String> {}
