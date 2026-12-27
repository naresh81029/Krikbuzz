package live.krikbuzz;

import java.util.List;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

interface Predictions extends JpaRepository<Prediction, Long> {
    boolean existsByFanAndInningsAndOverNumber(String fan, int innings, int over);
    java.util.Optional<Prediction> findByFanAndInningsAndOverNumber(String fan, int innings, int over);
    List<Prediction> findByInningsAndOverNumber(int innings, int over);

    record Rank(String name, Long points, Long predictions) {}

    @Query("""
        select new live.krikbuzz.Predictions$Rank(a.name, sum(p.points), count(p))
        from Prediction p, Account a
        where p.fan = a.email and p.points is not null
        group by a.email, a.name
        order by sum(p.points) desc, a.name, a.email
        """)
    List<Rank> leaderboard();
}
