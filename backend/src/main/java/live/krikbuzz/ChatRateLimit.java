package live.krikbuzz;

import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class ChatRateLimit {
    private final Accounts accounts;
    private final ChatAttempts attempts;

    ChatRateLimit(Accounts accounts, ChatAttempts attempts) {
        this.accounts = accounts;
        this.attempts = attempts;
    }

    @Transactional
    public String reserve(String email) {
        Account fan = accounts.lock(email)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        Instant now = Instant.now();
        if (attempts.countByFanAndAttemptedAtAfter(email, now.minusSeconds(10)) >= 5) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Five messages per 10 seconds");
        }
        attempts.save(new ChatAttempt(email, now));
        return fan.name;
    }

    @Scheduled(fixedDelay = 60000)
    @Transactional
    public void prune() {
        attempts.prune(Instant.now().minusSeconds(60));
    }
}
