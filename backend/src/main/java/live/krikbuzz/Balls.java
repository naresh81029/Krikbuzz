package live.krikbuzz;

import java.util.List;
import java.util.Optional;
import java.time.Instant;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface Balls extends JpaRepository<Ball, Long> {
    List<Ball> findBySeqGreaterThanOrderBySeq(long since, Pageable page);
    List<Ball> findBySeqGreaterThanOrderBySeq(long since);
    Optional<Ball> findFirstByOrderBySeqDesc();
    List<Ball> findByInningsOrderBySeq(int innings);

    @Query("""
        select b from Ball b where (b.recordedAt is null or b.recordedAt < :cutoff)
        and not exists (select c from Commentary c where c.seq = b.seq)
        order by b.seq
        """)
    List<Ball> missingCommentary(@Param("cutoff") Instant cutoff, Pageable page);

    @Query("""
        select b from Ball b where b.inningsComplete = true
        and (b.recordedAt is null or b.recordedAt < :cutoff)
        and not exists (select s from InningsSummary s where s.innings = b.innings)
        order by b.seq
        """)
    List<Ball> missingSummaries(@Param("cutoff") Instant cutoff, Pageable page);
}
