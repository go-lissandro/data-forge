package dev.lissandro.dataforge.web;

import dev.lissandro.dataforge.analysis.CoinAnalysis;
import dev.lissandro.dataforge.service.AnalysisService;
import dev.lissandro.dataforge.service.MarketOverview;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
public class ApiController {

    private final AnalysisService service;

    public ApiController(AnalysisService service) {
        this.service = service;
    }

    /** Termômetro geral do mercado. */
    @GetMapping("/overview")
    public MarketOverview overview() {
        return service.overview();
    }

    /** Todas as moedas, da mais forte para a mais fraca. */
    @GetMapping("/coins")
    public List<CoinAnalysis> coins() {
        return service.coins();
    }

    @GetMapping("/coins/{id}")
    public ResponseEntity<CoinAnalysis> coin(@PathVariable String id) {
        return ResponseEntity.of(service.coin(id));
    }

    /** Força uma atualização agora (com a CoinGecko grátis, leva alguns segundos por moeda). */
    @PostMapping("/refresh")
    public MarketOverview refresh() {
        return service.refresh();
    }
}
