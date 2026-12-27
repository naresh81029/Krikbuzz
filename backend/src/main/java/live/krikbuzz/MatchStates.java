package live.krikbuzz;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

interface MatchStates extends JpaRepository<MatchState, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from MatchState m where m.id = :id")
    Optional<MatchState> lock(@Param("id") String id);
}
