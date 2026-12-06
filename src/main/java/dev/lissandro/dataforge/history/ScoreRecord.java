package dev.lissandro.dataforge.history;

import dev.lissandro.dataforge.analysis.BullScoreCalculator;
import dev.lissandro.dataforge.analysis.MarketPhase;
import dev.lissandro.dataforge.analysis.ScorePoint;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDate;

/** Score de uma moeda num dia. Um registro por moeda por dia; atualizações no mesmo dia sobrescrevem. */
@Entity
@Table(name = "score_record",
        uniqueConstraints = @UniqueConstraint(columnNames = {"coin_id", "ref_date"}),
        indexes = @Index(columnList = "ref_date"))
public class ScoreRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "coin_id", nullable = false, length = 64)
    private String coinId;

    @Column(name = "ref_date", nullable = false)
    private LocalDate date;

    private double price;
    private int score;

    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private MarketPhase phase;

    private double rsi14;
    private double distanceFromSma200;
    private double drawdownFromHigh;

    /** Versão da fórmula do score que gerou este registro (null = versão 1, antes deste campo existir). */
    private Integer formulaVersion;

    protected ScoreRecord() {
    }

    public ScoreRecord(String coinId, ScorePoint p) {
        this.coinId = coinId;
        this.date = p.date();
        update(p);
    }

    public void update(ScorePoint p) {
        this.price = p.price();
        this.score = p.score();
        this.phase = p.phase();
        this.rsi14 = p.rsi14();
        this.distanceFromSma200 = p.distanceFromSma200();
        this.drawdownFromHigh = p.drawdownFromHigh();
        this.formulaVersion = BullScoreCalculator.FORMULA_VERSION;
    }

    public String getCoinId() { return coinId; }
    public LocalDate getDate() { return date; }
    public double getPrice() { return price; }
    public int getScore() { return score; }
    public MarketPhase getPhase() { return phase; }
    public double getRsi14() { return rsi14; }
    public double getDistanceFromSma200() { return distanceFromSma200; }
    public double getDrawdownFromHigh() { return drawdownFromHigh; }
    public Integer getFormulaVersion() { return formulaVersion; }
}
