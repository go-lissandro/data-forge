package dev.lissandro.dataforge.alert;

import dev.lissandro.dataforge.service.AnalysisService;
import dev.lissandro.dataforge.service.CoinReport;
import dev.lissandro.dataforge.service.MarketRefreshed;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static dev.lissandro.dataforge.alert.Fixtures.coin;
import static dev.lissandro.dataforge.alert.Fixtures.market;
import static dev.lissandro.dataforge.analysis.MarketPhase.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class AlertServiceTest {

    private static final String TOKEN = "123:secret";
    private static final String URL = "https://telegram.test/bot" + TOKEN + "/sendMessage";

    private MockRestServiceServer server;
    private AlertStateRepository repo;
    private AnalysisService analysis;
    private AlertService service;
    private final List<AlertState> saved = new ArrayList<>();

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        TelegramProperties props = new TelegramProperties("https://telegram.test", TOKEN, "42", "https://painel.test");
        repo = mock(AlertStateRepository.class);
        when(repo.findAll()).thenAnswer(i -> List.copyOf(saved));
        when(repo.saveAll(anyIterable())).thenAnswer(i -> {
            Iterable<AlertState> states = i.getArgument(0);
            states.forEach(s -> { saved.removeIf(x -> x.getKey().equals(s.getKey())); saved.add(s); });
            return null;
        });
        analysis = mock(AnalysisService.class);
        Clock clock = Clock.fixed(Instant.parse("2026-12-07T12:00:00Z"), ZoneOffset.UTC);
        service = new AlertService(new TelegramClient(props, builder), repo, analysis, props, clock);
    }

    private MarketRefreshed refresh(CoinReport... coins) {
        return new MarketRefreshed(List.of(coins), market(20, BEAR, 40), true);
    }

    @Test
    void sendsConfirmedPhaseChangeOnce() {
        service.onRefresh(refresh(coin("solana", 22, BEAR, 40, false)));
        service.onRefresh(refresh(coin("solana", 34, ACUMULACAO, 48, false)));
        server.expect(org.springframework.test.web.client.ExpectedCount.once(), requestTo(URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.chat_id").value("42"))
                .andExpect(jsonPath("$.parse_mode").value("HTML"))
                .andExpect(jsonPath("$.text").value(org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("Solana"),
                        org.hamcrest.Matchers.containsString("Abrir painel"))))
                .andRespond(withSuccess("{\"ok\":true}", org.springframework.http.MediaType.APPLICATION_JSON));
        service.onRefresh(refresh(coin("solana", 35, ACUMULACAO, 48, false)));
        service.onRefresh(refresh(coin("solana", 36, ACUMULACAO, 48, false)));
        server.verify();
    }

    @Test
    void failedSendIsRetriedAndTokenIsHidden() {
        service.onRefresh(refresh(coin("solana", 22, BEAR, 40, false)));
        service.onRefresh(refresh(coin("solana", 34, ACUMULACAO, 48, false)));
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.BAD_GATEWAY));
        assertThatThrownBy(() -> service.checkAndSend(refresh(coin("solana", 35, ACUMULACAO, 48, false))))
                .isInstanceOf(TelegramClient.TelegramException.class)
                .message().doesNotContain(TOKEN);
        server.verify();
        server.reset();
        server.expect(requestTo(URL)).andRespond(withSuccess());
        assertThat(service.checkAndSend(refresh(coin("solana", 35, ACUMULACAO, 48, false)))).hasSize(1);
        server.verify();
    }

    @Test
    void incompleteRefreshDoesNotTouchMarketPhase() {
        service.checkAndSend(refresh(coin("bitcoin", 10, BEAR, 40, false)));
        var partial = new MarketRefreshed(List.of(coin("bitcoin", 10, BEAR, 40, false)), market(60, BULL_INICIAL, 40), false);
        service.checkAndSend(partial);
        assertThat(service.checkAndSend(partial)).isEmpty();
    }

    @Test
    void digestListsStrongestWeakestAndExtremes() {
        List<CoinReport> coins = List.of(
                coin("bitcoin", 6, BEAR, 21, false), coin("ethereum", 12, BEAR, 30, false),
                coin("solana", 30, ACUMULACAO, 45, false), coin("ripple", 4, BEAR, 23, false),
                coin("cardano", 15, BEAR, 33, false), coin("dogecoin", 9, BEAR, 35, false));
        String text = service.digest(market(13, BEAR, 8), coins);
        assertThat(text)
                .contains("Data Forge · 07/12")
                .contains("Mercado: <b>Bear market</b> · score médio 13 (-4 em 30 dias)")
                .contains("Fear &amp; Greed 8 (Medo extremo) · dominância do BTC 58,1%")
                .contains("Mais fortes: Solana 30 · Cardano 15 · Ethereum 12")
                .contains("Mais fracas: Ripple 4 · Bitcoin 6 · Dogecoin 9")
                .contains("Zonas de extremo: Bitcoin (RSI 21), Ripple (RSI 23), Fear &amp; Greed (8)")
                .contains("<a href=\"https://painel.test\">Abrir painel →</a>");
    }

    @Test
    void digestSkippedBeforeFirstAnalysis() {
        var empty = new dev.lissandro.dataforge.service.MarketOverview("binance", null, 0, 0, null, null, null, null,
                java.util.Map.of(), null, List.of());
        when(analysis.overview()).thenReturn(empty);
        service.sendDigest();
        server.verify();
    }

    @Test
    void testMessageIsRateLimited() {
        server.expect(org.springframework.test.web.client.ExpectedCount.once(), requestTo(URL)).andRespond(withSuccess());
        service.sendTest();
        assertThatThrownBy(service::sendTest).hasMessageContaining("Aguarde");
        server.verify();
    }

    @Test
    void longMessagesAreSplitOnLines() {
        String line = "x".repeat(1500);
        List<String> parts = TelegramClient.split(String.join("\n", line, line, line, line));
        assertThat(parts).hasSize(2).allSatisfy(p -> assertThat(p.length()).isLessThanOrEqualTo(TelegramClient.MAX_LENGTH));
    }
}
