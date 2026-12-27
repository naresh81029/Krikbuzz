package live.krikbuzz;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class Registration {
    private final EntityManager entityManager;

    Registration(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Transactional
    Account create(String email, String name, String hash, String role) {
        Account account = new Account(email, name, hash, role);
        entityManager.persist(account);
        entityManager.flush();
        return account;
    }
}
