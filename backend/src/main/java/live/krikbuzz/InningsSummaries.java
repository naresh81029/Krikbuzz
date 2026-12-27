package live.krikbuzz;

import org.springframework.data.jpa.repository.JpaRepository;

interface InningsSummaries extends JpaRepository<InningsSummary, Integer> {
    java.util.Optional<InningsSummary> findFirstByOrderByInningsDesc();
}
