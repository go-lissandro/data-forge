package dev.lissandro.dataforge.cycle;

import java.time.LocalDate;

/** Índice Fear &amp; Greed de um dia: 0 = medo extremo, 100 = ganância extrema. */
public record FearGreedPoint(LocalDate date, int value, String label) {
}
