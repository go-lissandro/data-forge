package dev.lissandro.dataforge.alert;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Último estado já avisado de algo que gera alerta (fase de uma moeda, zona de extremo...).
 * Guardado no banco para não repetir alertas depois de um reinício.
 *
 * @see AlertDetector
 */
@Entity
@Table(name = "alert_state")
public class AlertState {

    @Id
    @Column(name = "state_key", length = 80)
    private String key;

    /** Valor confirmado (o último avisado, ou o primeiro visto). */
    @Column(length = 40)
    private String confirmed;

    /** Valor novo esperando confirmação. */
    @Column(length = 40)
    private String candidate;

    private int candidateCount;

    private Instant updatedAt;

    protected AlertState() {
    }

    public AlertState(String key) {
        this.key = key;
    }

    /** Cópia, para o detector não alterar o que foi carregado antes de o envio dar certo. */
    AlertState copy() {
        AlertState c = new AlertState(key);
        c.confirmed = confirmed;
        c.candidate = candidate;
        c.candidateCount = candidateCount;
        c.updatedAt = updatedAt;
        return c;
    }

    public String getKey() { return key; }
    public String getConfirmed() { return confirmed; }
    public String getCandidate() { return candidate; }
    public int getCandidateCount() { return candidateCount; }
    public Instant getUpdatedAt() { return updatedAt; }

    void setConfirmed(String confirmed) { this.confirmed = confirmed; }
    void setCandidate(String candidate, int count) { this.candidate = candidate; this.candidateCount = count; }
    void touch(Instant now) { this.updatedAt = now; }
}
