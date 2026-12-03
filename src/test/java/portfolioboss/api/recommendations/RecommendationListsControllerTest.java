package portfolioboss.api.recommendations;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import portfolioboss.api.marketdata.response.CompanyInfoResponse;
import portfolioboss.api.recommendations.response.CorrelationResponse;
import portfolioboss.api.recommendations.response.FollowedStockResponse;
import portfolioboss.api.recommendations.response.ListedStockResponse;
import portfolioboss.api.recommendations.response.RecommendationListResponse;
import portfolioboss.api.recommendations.response.RecommendationListsResponse;
import portfolioboss.model.recommendations.RecommendationCheck;
import portfolioboss.model.recommendations.RecommendationList;
import portfolioboss.model.recommendations.RuleInWords;
import portfolioboss.model.recommendations.ScreenedStock;
import portfolioboss.sources.CompanyFacts;
import portfolioboss.sources.EarningsDate;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pins the JSON of {@code GET /api/recommendation-lists} — what the new page will read (session 3ג) — with a made-up
 * response, so it needs neither TWS nor a database; how the lists are worked out is tested in
 * {@code RecommendationListsReadServiceTest}.
 */
@WebMvcTest(RecommendationListsController.class)
class RecommendationListsControllerTest {

    private static final Instant DOWNLOADED_AT = Instant.parse("2026-11-29T21:10:00Z");
    private static final Instant STARRED_AT = Instant.parse("2026-11-30T21:05:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RecommendationListsReadService recommendationListsReadService;

    /** Before the first download: an answer, not an error — the page says why there is no list. */
    @Test
    void beforeTheFirstDownloadAnswersWithNoList() throws Exception {
        given(recommendationListsReadService.currentLists())
                .willReturn(new RecommendationListsResponse(false, null, List.of(), 3, List.of()));

        mockMvc.perform(get("/api/recommendation-lists"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.finvizConnected").value(false))
                .andExpect(jsonPath("$.downloadedAt").value(nullValue()))
                .andExpect(jsonPath("$.lists").value(empty()))
                .andExpect(jsonPath("$.followedStocks").value(empty()));
    }

    @Test
    void servesTheListsWithTheFieldNamesTheUiWillUse() throws Exception {
        given(recommendationListsReadService.currentLists()).willReturn(new RecommendationListsResponse(true,
                DOWNLOADED_AT, List.of(new RecommendationListResponse(RecommendationList.FAST_GROWTH, 45,
                List.of(new RuleInWords("Gross margin over 50%", List.of("grossMarginPercent"))),
                "Sorted by sales growth over the past 5 years, highest first.", "salesGrowthPast5YearsPercent", true,
                List.of(new RuleInWords("Gross margin 70% or more", List.of("grossMarginPercent"))),
                List.of(velq()))), 3,
                List.of(new FollowedStockResponse(5, "VELQ", STARRED_AT, 92.4, 8.2, true, DOWNLOADED_AT, velq()))));

        mockMvc.perform(get("/api/recommendation-lists"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.finvizConnected").value(true))
                .andExpect(jsonPath("$.downloadedAt").value("2026-11-29T21:10:00Z"))
                .andExpect(jsonPath("$.mostRecommendationsInAList").value(3))
                .andExpect(jsonPath("$.lists[0].recommendationList").value("FAST_GROWTH"))
                .andExpect(jsonPath("$.lists[0].stockCountInTheScreen").value(45))
                .andExpect(jsonPath("$.lists[0].screenRules[0].words").value("Gross margin over 50%"))
                .andExpect(jsonPath("$.lists[0].screenRules[0].metrics[0]").value("grossMarginPercent"))
                .andExpect(jsonPath("$.lists[0].orderInWords")
                        .value("Sorted by sales growth over the past 5 years, highest first."))
                .andExpect(jsonPath("$.lists[0].sortedByMetric").value("salesGrowthPast5YearsPercent"))
                .andExpect(jsonPath("$.lists[0].sortedFromTheHighest").value(true))
                .andExpect(jsonPath("$.lists[0].recommendationRule[0].words").value("Gross margin 70% or more"))
                .andExpect(jsonPath("$.lists[0].stocks[0].recommendationChecks[0].words")
                        .value("Gross margin 70% or more"))
                .andExpect(jsonPath("$.lists[0].stocks[0].recommendationChecks[0].metrics[0]")
                        .value("grossMarginPercent"))
                .andExpect(jsonPath("$.lists[0].stocks[0].recommendationChecks[0].passes").value(true))
                .andExpect(jsonPath("$.lists[0].stocks[0].listedStockId").value(17))
                .andExpect(jsonPath("$.lists[0].stocks[0].conId").value(9001))
                .andExpect(jsonPath("$.lists[0].stocks[0].figures.symbol").value("VELQ"))
                .andExpect(jsonPath("$.lists[0].stocks[0].figures.grossMarginPercent").value(85.0))
                .andExpect(jsonPath("$.lists[0].stocks[0].upsideToTheAnalystsTargetPercent").value(29.2))
                .andExpect(jsonPath("$.lists[0].stocks[0].placeAmongTheRecommendations").value(1))
                .andExpect(jsonPath("$.lists[0].stocks[0].alsoInLists[0]").value("VALUE"))
                .andExpect(jsonPath("$.lists[0].stocks[0].heldByInvestorIds[0]").value(1))
                .andExpect(jsonPath("$.lists[0].stocks[0].momentum").value(nullValue()))
                .andExpect(jsonPath("$.lists[0].stocks[0].companyInfo.answeredBy").value("Finviz"))
                .andExpect(jsonPath("$.lists[0].stocks[0].companyInfo.nextEarningsDate.date").value("2026-12-08"))
                .andExpect(jsonPath("$.lists[0].stocks[0].correlations[0].symbol").value("AAPL"))
                .andExpect(jsonPath("$.lists[0].stocks[0].analysis").value(nullValue()))
                .andExpect(jsonPath("$.followedStocks[0].followedStockId").value(5))
                .andExpect(jsonPath("$.followedStocks[0].symbol").value("VELQ"))
                .andExpect(jsonPath("$.followedStocks[0].followedAt").value("2026-11-30T21:05:00Z"))
                .andExpect(jsonPath("$.followedStocks[0].priceAtTheStar").value(92.4))
                .andExpect(jsonPath("$.followedStocks[0].changeSinceTheStarPercent").value(8.2))
                .andExpect(jsonPath("$.followedStocks[0].inTheLists").value(true))
                .andExpect(jsonPath("$.followedStocks[0].figuresDownloadedAt").value("2026-11-29T21:10:00Z"))
                .andExpect(jsonPath("$.followedStocks[0].stock.listedStockId").value(17));
    }

    @Test
    void isReadOnly() throws Exception {
        mockMvc.perform(post("/api/recommendation-lists")).andExpect(status().isMethodNotAllowed());
        mockMvc.perform(put("/api/recommendation-lists")).andExpect(status().isMethodNotAllowed());
        mockMvc.perform(delete("/api/recommendation-lists")).andExpect(status().isMethodNotAllowed());
    }

    /** First in fast growth, also in value, held by investor 1, moving with AAPL; its closes not read yet. */
    private ListedStockResponse velq() {
        EarningsDate nextReport = new EarningsDate(LocalDate.of(2026, 12, 8), EarningsDate.AFTER_THE_MARKET_CLOSES);
        ScreenedStock figures = new ScreenedStock("VELQ", "Velquor Bio", "Healthcare", "Biotechnology", "USA",
                10_300.0, 100.0, 101.5, 40.2, 1.3, 11.7, 9.8, 60.1, 14.9, 212.4, 38.2, 85.0, 21.5, 11.8, 1.32,
                nextReport, 129.2, 1.4);
        CompanyInfoResponse companyInfo = new CompanyInfoResponse("Finviz", DOWNLOADED_AT, nextReport, true,
                new CompanyFacts(38.2, 11.8, 1.32, 101.5), List.of());
        return new ListedStockResponse(17, 9001, figures, 29.2, 1, List.of(RecommendationList.VALUE), List.of(1L),
                null, companyInfo, List.of(new CorrelationResponse(3, "AAPL", 0.82, true)), null,
                List.of(new RecommendationCheck("Gross margin 70% or more", List.of("grossMarginPercent"), true)));
    }
}
