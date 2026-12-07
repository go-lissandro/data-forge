package dev.lissandro.dataforge.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Sobe a aplicação inteira com a fonte demo (sem internet). */
@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class ApiControllerTest {

    @Autowired
    MockMvc mvc;

    @Test
    void overviewSummarizesAllCoins() throws Exception {
        mvc.perform(get("/api/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("demo"))
                .andExpect(jsonPath("$.coinsAnalyzed").value(3))
                .andExpect(jsonPath("$.phase").exists())
                .andExpect(jsonPath("$.failures", hasSize(0)));
    }

    @Test
    void coinsAreSortedByScore() throws Exception {
        String body = mvc.perform(get("/api/coins"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andReturn().getResponse().getContentAsString();
        var scores = com.jayway.jsonpath.JsonPath.<java.util.List<Integer>>read(body, "$[*].score");
        org.assertj.core.api.Assertions.assertThat(scores).isSortedAccordingTo(java.util.Comparator.reverseOrder());
    }

    @Test
    void singleCoinAndNotFound() throws Exception {
        mvc.perform(get("/api/coins/ethereum"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.coinId").value("ethereum"))
                .andExpect(jsonPath("$.signals").isArray());
        mvc.perform(get("/api/coins/nao-existe")).andExpect(status().isNotFound());
    }

    @Test
    void refreshReturnsOverview() throws Exception {
        mvc.perform(post("/api/refresh"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.coinsAnalyzed").value(3));
    }

    @Test
    void coinsCarryPhaseHistory() throws Exception {
        mvc.perform(get("/api/coins/bitcoin"))
                .andExpect(jsonPath("$.phaseSince").exists())
                .andExpect(jsonPath("$.scoreChange30d").isNumber());
    }

    @Test
    void historyEndpointsReturnBackfilledDays() throws Exception {
        mvc.perform(get("/api/coins/bitcoin/history?days=30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(org.hamcrest.Matchers.greaterThanOrEqualTo(29))))
                .andExpect(jsonPath("$[0].score").isNumber());
        mvc.perform(get("/api/overview/history?days=30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].coins").value(3));
    }

    @Test
    void backtestCoversWholeHistory() throws Exception {
        mvc.perform(get("/api/backtest/bitcoin"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.from").value(org.hamcrest.Matchers.startsWith("2018-")))
                .andExpect(jsonPath("$.stats", hasSize(5)))
                .andExpect(jsonPath("$.baseline.share").value(1.0))
                .andExpect(jsonPath("$.formulaVersion").value(2))
                .andExpect(jsonPath("$.periods", hasSize(2)))
                .andExpect(jsonPath("$.periods[1].label").value("2023 em diante"))
                .andExpect(jsonPath("$.extremes[0].code").value("RSI_LT_25"))
                .andExpect(jsonPath("$.stats[0].median90d").exists());
        mvc.perform(get("/api/backtest/nao-existe")).andExpect(status().isNotFound());
    }

    @Test
    void consistencyCoversAllCoinsAndSignals() throws Exception {
        mvc.perform(get("/api/backtest/consistency"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.coins", hasSize(3)))
                .andExpect(jsonPath("$.rows", hasSize(4)))
                .andExpect(jsonPath("$.rows[0].code").value("BULL"))
                .andExpect(jsonPath("$.rows[0].excess90d", hasSize(3)));
    }

    @Test
    void cycleIsOffInTests() throws Exception {
        mvc.perform(get("/api/overview")).andExpect(jsonPath("$.cycle").doesNotExist());
    }

    @Test
    void servesPages() throws Exception {
        mvc.perform(get("/index.html")).andExpect(status().isOk());
        mvc.perform(get("/backtest.html")).andExpect(status().isOk());
    }

    @Test
    void alertsAreOffWithoutTelegramConfig() throws Exception {
        mvc.perform(get("/api/alerts")).andExpect(jsonPath("$.enabled").value(false));
        mvc.perform(post("/api/alerts/test"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("TELEGRAM_BOT_TOKEN")));
    }
}
