package dev.lissandro.dataforge.analysis;

/** Fase do ciclo, do pior para o mais esticado. */
public enum MarketPhase {
    BEAR("Bear market", "Tendência de baixa: preço abaixo da média de 200 dias e sem força."),
    ACUMULACAO("Acumulação", "Mercado de lado ou se recuperando; a tendência ainda não virou."),
    BULL_INICIAL("Bull inicial", "Tendência virando para alta, com espaço para subir."),
    BULL("Bull market", "Tendência de alta clara, com momentum e perto das máximas."),
    EUFORIA("Euforia", "Alta muito esticada e sobrecomprada: risco de correção forte.");

    private final String label;
    private final String description;

    MarketPhase(String label, String description) {
        this.label = label;
        this.description = description;
    }

    public String getLabel() {
        return label;
    }

    public String getDescription() {
        return description;
    }
}
