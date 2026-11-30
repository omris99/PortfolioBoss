package portfolioboss.api.recommendations;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import portfolioboss.ai.ClaudeReply;
import portfolioboss.ai.StockAnalysisOutcome;
import portfolioboss.ai.StockAnalysisRun;
import portfolioboss.exceptions.AnalysisOffException;
import portfolioboss.exceptions.ListedStockNotFoundException;
import portfolioboss.recommendations.ListedStockAnalysisService;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@code POST /api/recommendation-lists/analysis}'s status codes, its JSON and the JSON-only rule, with the service
 * mocked: no test searches or calls Claude; what is analyzed and stored is {@code ListedStockAnalysisServiceTest}'s.
 */
@WebMvcTest(ListedStockAnalysisController.class)
class ListedStockAnalysisControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ListedStockAnalysisService listedStockAnalysisService;

    @Test
    void answersWithTheRunsFigures() throws Exception {
        ClaudeReply reply = new ClaudeReply(null, "claude-sonnet-5-5", 10_500, 900, new BigDecimal("0.030000"));
        given(listedStockAnalysisService.analyze(17))
                .willReturn(new StockAnalysisRun(List.of(new StockAnalysisOutcome("VELQ", reply, null, null))));

        postAnalysis("{\"listedStockId\": 17}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.analyzed").value(1))
                .andExpect(jsonPath("$.inputTokens").value(10_500))
                .andExpect(jsonPath("$.costUsd").value(0.03));
    }

    @Test
    void aMissingStockIsABadRequest() throws Exception {
        postAnalysis("{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("listedStockId: must not be null"));
    }

    @Test
    void anUnknownStockIsNotFound() throws Exception {
        given(listedStockAnalysisService.analyze(999)).willThrow(new ListedStockNotFoundException(999));

        postAnalysis("{\"listedStockId\": 999}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("No stock of the Recommendations lists with id 999"));
    }

    @Test
    void withoutAKeyTheAnalysisIsOff() throws Exception {
        given(listedStockAnalysisService.analyze(17)).willThrow(
                new AnalysisOffException("The analysis is off: TAVILY_API_KEY is not set in config/local.env"));

        postAnalysis("{\"listedStockId\": 17}")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail")
                        .value("The analysis is off: TAVILY_API_KEY is not set in config/local.env"));
    }

    /** A page on another site can send a form without asking first, never JSON: a paid run must not start from a form. */
    @Test
    void acceptsJsonOnly() throws Exception {
        mockMvc.perform(post("/api/recommendation-lists/analysis")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED).content("listedStockId=17"))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void answersOnlyAPost() throws Exception {
        mockMvc.perform(get("/api/recommendation-lists/analysis")).andExpect(status().isMethodNotAllowed());
    }

    private ResultActions postAnalysis(String body) throws Exception {
        return mockMvc.perform(post("/api/recommendation-lists/analysis")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
