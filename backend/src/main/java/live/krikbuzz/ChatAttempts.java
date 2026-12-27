package live.krikbuzz;

import java.time.Instant;
import org.springframework.data.jpa.repository.*;

interface ChatAttempts extends JpaRepository<ChatAttempt, Long> {
    long countByFanAndAttemptedAtAfter(String fan, Instant cutoff);

    @Modifying
    @Query("delete from ChatAttempt a where a.attemptedAt < :cutoff")
    void prune(@org.springframework.data.repository.query.Param("cutoff") Instant cutoff);
}
