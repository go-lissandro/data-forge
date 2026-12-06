package dev.lissandro.dataforge.history;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ScoreRecordRepository extends JpaRepository<ScoreRecord, Long> {

    Optional<ScoreRecord> findByCoinIdAndDate(String coinId, LocalDate date);

    List<ScoreRecord> findByCoinIdAndDateGreaterThanEqualOrderByDate(String coinId, LocalDate from);

    List<ScoreRecord> findByCoinIdAndDateBetweenOrderByDate(String coinId, LocalDate from, LocalDate to);

    long countByCoinId(String coinId);

    long countByCoinIdAndFormulaVersion(String coinId, Integer formulaVersion);

    /** Apaga os registros da moeda calculados com outra versão da fórmula (inclusive os sem versão). */
    @Modifying
    @Query("delete from ScoreRecord r where r.coinId = :coinId and (r.formulaVersion is null or r.formulaVersion <> :version)")
    int deleteOutdated(String coinId, Integer version);

    /** Média diária dos scores de todas as moedas. */
    @Query("""
            select new dev.lissandro.dataforge.history.MarketScoreDay(r.date, avg(r.score), count(r))
            from ScoreRecord r where r.date >= :from group by r.date order by r.date""")
    List<MarketScoreDay> marketAverageSince(LocalDate from);
}
