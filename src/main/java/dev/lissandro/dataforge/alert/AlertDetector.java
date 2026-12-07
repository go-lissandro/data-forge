package dev.lissandro.dataforge.alert;

import dev.lissandro.dataforge.analysis.CoinAnalysis;
import dev.lissandro.dataforge.analysis.MarketPhase;
import dev.lissandro.dataforge.service.CoinReport;
import dev.lissandro.dataforge.service.MarketOverview;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static dev.lissandro.dataforge.alert.MessageFormat.coinName;
import static dev.lissandro.dataforge.alert.MessageFormat.fmt;

/**
 * Decide o que vira alerta comparando a análise atual com o último estado avisado.
 *
 * <ul>
 *   <li><b>Mudanças</b> (fase da moeda, fase do mercado, cruzamento das médias) só são avisadas quando
 *   o valor novo aparece em {@value #CONFIRMATIONS} atualizações seguidas, para uma moeda oscilando
 *   perto de um limite não gerar alertas em sequência.</li>
 *   <li><b>Zonas de extremo</b> avisam na entrada e só podem avisar de novo depois de sair com folga
 *   (RSI acima de {@value #RSI_REARM}; Fear &amp; Greed acima de {@value #FNG_REARM}).</li>
 *   <li>Na primeira vez que vê algo, só guarda o estado, sem avisar.</li>
 * </ul>
 *
 * Não grava nada: devolve os eventos e os estados alterados, e quem chama decide se salva
 * (só depois de enviar a mensagem com sucesso, para um envio que falhou ser tentado de novo).
 */
public class AlertDetector {

    static final int CONFIRMATIONS = 2;
    static final double RSI_TRIGGER = 25;
    static final double RSI_REARM = 30;
    static final int FNG_TRIGGER = 15;
    static final int FNG_REARM = 25;

    private static final String ARMED = "ARMED";
    private static final String FIRED = "FIRED";

    private final Map<String, AlertState> states;
    private final Instant now;
    private final List<AlertEvent> events = new ArrayList<>();
    private final List<AlertState> changed = new ArrayList<>();

    public AlertDetector(Map<String, AlertState> states, Instant now) {
        this.states = states;
        this.now = now;
    }

    public record Result(List<AlertEvent> events, List<AlertState> changedStates) {
    }

    public Result detect(List<CoinReport> coins, MarketOverview overview) {
        for (CoinReport report : coins) {
            CoinAnalysis a = report.analysis();
            String name = coinName(a.coinId());

            confirmChange("phase:" + a.coinId(), a.phase().name(), (from, to) -> new AlertEvent(
                    AlertEvent.Type.PHASE_CHANGE, a.coinId(),
                    fmt("%s <b>%s</b>: %s → %s · score %d · RSI %.0f · preço %+.1f%% vs. média de 200 dias",
                            MessageFormat.icon(MarketPhase.valueOf(to)), name,
                            MessageFormat.label(from), MessageFormat.label(to),
                            a.score(), a.rsi14(), a.distanceFromSma200())));

            confirmChange("cross:" + a.coinId(), a.goldenCross() ? "GOLDEN" : "DEATH", (from, to) -> "GOLDEN".equals(to)
                    ? new AlertEvent(AlertEvent.Type.GOLDEN_CROSS, a.coinId(),
                    fmt("📈 <b>%s</b>: cruz dourada · média de 50 dias passou acima da de 200", name))
                    : new AlertEvent(AlertEvent.Type.DEATH_CROSS, a.coinId(),
                    fmt("📉 <b>%s</b>: cruz da morte · média de 50 dias passou abaixo da de 200", name)));

            threshold("rsi:" + a.coinId(), a.rsi14() < RSI_TRIGGER, a.rsi14() > RSI_REARM, () -> new AlertEvent(
                    AlertEvent.Type.EXTREME_OVERSOLD, a.coinId(),
                    fmt("🟣 <b>%s</b> entrou em zona de extremo: RSI %.0f (sobrevenda extrema) · score %d",
                            name, a.rsi14(), a.score())));
        }

        if (overview.phase() != null) {
            confirmChange("phase:_market", overview.phase().name(), (from, to) -> new AlertEvent(
                    AlertEvent.Type.MARKET_PHASE_CHANGE, null,
                    fmt("%s <b>Mercado</b>: %s → %s · score médio %d",
                            MessageFormat.icon(MarketPhase.valueOf(to)),
                            MessageFormat.label(from), MessageFormat.label(to), overview.averageScore())));
        }

        if (overview.cycle() != null && overview.cycle().fearGreed() != null) {
            int fg = overview.cycle().fearGreed();
            threshold("fng", fg <= FNG_TRIGGER, fg > FNG_REARM, () -> new AlertEvent(
                    AlertEvent.Type.EXTREME_FEAR, null,
                    fmt("🟣 <b>Fear &amp; Greed em %d</b> (medo extremo): zona de extremo do mercado", fg)));
        }
        return new Result(List.copyOf(events), List.copyOf(changed));
    }

    @FunctionalInterface
    interface ChangeEvent {
        AlertEvent create(String from, String to);
    }

    /** Avisa quando o valor muda e a mudança se repete em {@link #CONFIRMATIONS} atualizações seguidas. */
    void confirmChange(String key, String value, ChangeEvent event) {
        AlertState s = state(key);
        if (s.getConfirmed() == null) {
            s.setConfirmed(value);
            s.setCandidate(null, 0);
            mark(s);
            return;
        }
        if (value.equals(s.getConfirmed())) {
            if (s.getCandidate() != null) {
                s.setCandidate(null, 0);
                mark(s);
            }
            return;
        }
        int count = value.equals(s.getCandidate()) ? s.getCandidateCount() + 1 : 1;
        if (count >= CONFIRMATIONS) {
            events.add(event.create(s.getConfirmed(), value));
            s.setConfirmed(value);
            s.setCandidate(null, 0);
        } else {
            s.setCandidate(value, count);
        }
        mark(s);
    }

    /** Avisa ao entrar na zona; rearma só depois de sair com folga. */
    void threshold(String key, boolean inZone, boolean rearm, java.util.function.Supplier<AlertEvent> event) {
        AlertState s = state(key);
        if (s.getConfirmed() == null) {
            // primeira vez: se já está na zona, considera avisado (não manda alerta de algo antigo)
            s.setConfirmed(inZone ? FIRED : ARMED);
            mark(s);
            return;
        }
        if (ARMED.equals(s.getConfirmed()) && inZone) {
            events.add(event.get());
            s.setConfirmed(FIRED);
            mark(s);
        } else if (FIRED.equals(s.getConfirmed()) && rearm) {
            s.setConfirmed(ARMED);
            mark(s);
        }
    }

    private AlertState state(String key) {
        return states.computeIfAbsent(key, AlertState::new);
    }

    private void mark(AlertState s) {
        s.touch(now);
        if (!changed.contains(s)) changed.add(s);
    }

    /** Indexa por chave, em cópias: nada do que foi carregado muda até o estado ser gravado. */
    static Map<String, AlertState> index(List<AlertState> all) {
        Map<String, AlertState> map = new java.util.HashMap<>();
        all.forEach(s -> map.put(s.getKey(), s.copy()));
        return map;
    }
}
