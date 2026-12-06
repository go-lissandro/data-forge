package dev.lissandro.dataforge.cycle;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;

/** Indicadores de ciclo de um dia. Os campos podem ser nulos (o Fear &amp; Greed tem histórico desde 2018; a dominância só desde que o Data Forge roda). */
@Entity
@Table(name = "cycle_record")
public class CycleRecord {

    @Id
    @Column(name = "ref_date")
    private LocalDate date;

    private Integer fearGreed;

    @Column(length = 32)
    private String fearGreedLabel;

    private Double btcDominance;

    protected CycleRecord() {
    }

    public CycleRecord(LocalDate date) {
        this.date = date;
    }

    public LocalDate getDate() { return date; }
    public Integer getFearGreed() { return fearGreed; }
    public String getFearGreedLabel() { return fearGreedLabel; }
    public Double getBtcDominance() { return btcDominance; }

    public void setFearGreed(int value, String label) {
        this.fearGreed = value;
        this.fearGreedLabel = label;
    }

    public void setBtcDominance(double btcDominance) {
        this.btcDominance = btcDominance;
    }
}
