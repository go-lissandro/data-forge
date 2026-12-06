package dev.lissandro.dataforge.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Sobe a aplicação inteira com a fonte demo (sem internet). */
@SpringBootTest(properties = {"dataforge.source=demo", "dataforge.coins=bitcoin,ethereum,solana"})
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
    void servesDashboard() throws Exception {
        mvc.perform(get("/index.html")).andExpect(status().isOk());
    }
}
