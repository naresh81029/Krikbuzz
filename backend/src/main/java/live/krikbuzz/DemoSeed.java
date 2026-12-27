package live.krikbuzz;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class DemoSeed {
    private final EntityManager entityManager;

    DemoSeed(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Transactional
    public void insert() {
        entityManager.persist(new MatchState(MatchService.DEMO));
        entityManager.flush();
    }
}
