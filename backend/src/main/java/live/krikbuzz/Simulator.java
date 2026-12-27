package live.krikbuzz;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.annotation.Bean;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class Simulator {
    private final MatchService matches;
    private final boolean enabled;

    Simulator(MatchService matches, @Value("${app.simulation}") boolean enabled) {
        this.matches = matches;
        this.enabled = enabled;
    }

    // Complete database initialization before Tomcat begins accepting requests.
    @Bean SmartInitializingSingleton initializeMatch(MatchStates states, DemoSeed seed) {
        return () -> {
            if (states.existsById(MatchService.DEMO)) return;
            try {
                seed.insert();
            } catch (DataIntegrityViolationException e) {
                if (!states.existsById(MatchService.DEMO)) throw e;
            }
        };
    }

    @Scheduled(fixedRate = 250, initialDelay = 1000)
    void tick() {
        if (enabled) matches.simulate(MatchService.DEMO, true);
    }
}
