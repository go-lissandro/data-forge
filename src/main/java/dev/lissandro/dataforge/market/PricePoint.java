package dev.lissandro.dataforge.market;

import java.time.LocalDate;

/** Preço de fechamento de um dia. */
public record PricePoint(LocalDate date, double price) {
}
