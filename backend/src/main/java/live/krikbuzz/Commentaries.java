package live.krikbuzz;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface Commentaries extends JpaRepository<Commentary, Long> {
    List<Commentary> findTop100ByOrderBySeqDesc();
}
