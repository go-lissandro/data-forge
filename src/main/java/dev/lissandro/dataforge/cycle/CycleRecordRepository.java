package dev.lissandro.dataforge.cycle;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface CycleRecordRepository extends JpaRepository<CycleRecord, LocalDate> {

    List<CycleRecord> findByDateGreaterThanEqualOrderByDate(LocalDate from);

    long countByFearGreedNotNull();
}
