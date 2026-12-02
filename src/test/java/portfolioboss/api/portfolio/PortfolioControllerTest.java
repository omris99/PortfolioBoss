package portfolioboss.api.portfolio;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import portfolioboss.ai.AnalystAction;
import portfolioboss.ai.AnalystActionType;
import portfolioboss.ai.AnalystRating;
import portfolioboss.ai.Headline;
import portfolioboss.ai.MoveReason;
import portfolioboss.ai.NewsEvent;
import portfolioboss.ai.NewsEventType;
import portfolioboss.ai.RatingCounts;
import portfolioboss.ai.Sentiment;
import portfolioboss.ai.SourceConsensus;
import portfolioboss.api.analysis.response.EstimatedAnalysisCostResponse;
import portfolioboss.api.analysis.response.StockAnalysisResponse;
import portfolioboss.api.investors.response.CashMovementResponse;
import portfolioboss.api.investors.response.InvestorQuantityResponse;
import portfolioboss.api.investors.response.InvestorResponse;
import portfolioboss.api.marketdata.response.AnalystTargetResponse;
import portfolioboss.api.marketdata.response.CompanyInfoResponse;
import portfolioboss.api.marketdata.response.MomentumResponse;
import portfolioboss.api.portfolio.response.ClosedPositionResponse;
import portfolioboss.api.portfolio.response.ClosedPositionSource;
import portfolioboss.api.portfolio.response.HoldingResponse;
import portfolioboss.api.portfolio.response.PortfolioResponse;
import portfolioboss.api.portfolio.response.StockSplitResponse;
import portfolioboss.api.portfolio.response.TradeResponse;
import portfolioboss.api.portfolio.response.TranslatedTradeResponse;
import portfolioboss.ib.AnalystPriceTarget;
import portfolioboss.model.analysis.AnalystConsensus;
import portfolioboss.model.analysis.AnalystTrend;
import portfolioboss.model.analysis.HoldingSignal;
import portfolioboss.model.investors.CashMovementType;
import portfolioboss.model.investors.InvestorWarning;
import portfolioboss.model.investors.InvestorWarningType;
import portfolioboss.model.marketdata.MomentumLabel;
import portfolioboss.model.marketdata.RiskSign;
import portfolioboss.model.portfolio.HoldingStatus;
import portfolioboss.model.portfolio.HoldingWarning;
import portfolioboss.model.portfolio.HoldingWarningType;
import portfolioboss.model.portfolio.TradeSide;
import portfolioboss.sources.CompanyFacts;
import portfolioboss.sources.EarningsDate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.hamcrest.Matchers.closeTo;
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
 * Pins the JSON contract the UI depends on ({@code ui/src/types/portfolio.ts}) using made-up responses, so it
 * needs neither TWS nor a database. {@code @WebMvcTest} starts only Spring's web layer; {@code MockMvc} sends
 * it fake HTTP requests without a real server; {@code @MockitoBean} replaces {@link PortfolioReadService} with
 * a stand-in whose answers each test chooses. The path from the database to the response — including how
 * {@code firstBuyDate} / {@code lastSellDate} / {@code holdingDays} are actually derived — is tested in
 * {@code PortfolioReadServiceTest}; here the values are just made up to pin the JSON shape.
 */
@WebMvcTest(PortfolioController.class)
class PortfolioControllerTest {

    private static final String ACCOUNT = "U1234567";
    private static final Instant AS_OF = Instant.parse("2026-09-19T08:05:00Z");
    private static final String NO_TRADES_MESSAGE = "No buy entered yet, so the buy date and holding period are unknown.";
    private static final String SOLD_TOO_MANY = "Sold 7 shares but bought 5 in this period: check its trades.";
    private static final String NEGATIVE_CASH_MESSAGE = "The cash comes to -120.00 USD: a deposit may be missing.";
    private static final long ACCOUNT_OWNER_ID = 1;
    private static final long OTHER_INVESTOR_ID = 2;
    private static final String FINANCHILL = "https://financhill.com/aapl";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PortfolioReadService portfolioReadService;

    @Test
    void answers503WhenNothingHasBeenSyncedYet() throws Exception {
        given(portfolioReadService.currentPortfolio()).willReturn(Optional.empty());

        mockMvc.perform(get("/api/portfolio"))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void servesThePortfolioWithTheFieldNamesTheUiExpects() throws Exception {
        given(portfolioReadService.currentPortfolio()).willReturn(Optional.of(portfolioWith(apple())));

        mockMvc.perform(get("/api/portfolio"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.account").value(ACCOUNT))
                .andExpect(jsonPath("$.netLiquidation").value(100_000.0))
                .andExpect(jsonPath("$.totalCashValue").value(25_000.0))
                .andExpect(jsonPath("$.holdings[0].symbol").value("AAPL"))
                .andExpect(jsonPath("$.holdings[0].secType").value("STK"))
                .andExpect(jsonPath("$.holdings[0].currency").value("USD"))
                .andExpect(jsonPath("$.holdings[0].position").value(10.0))
                .andExpect(jsonPath("$.holdings[0].averageCost").value(150.0))
                .andExpect(jsonPath("$.holdings[0].marketPrice").value(200.0))
                .andExpect(jsonPath("$.holdings[0].marketValue").value(2000.0))
                .andExpect(jsonPath("$.holdings[0].unrealizedPnl").value(500.0))
                .andExpect(jsonPath("$.holdings[0].realizedPnl").value(25.0))
                .andExpect(jsonPath("$.holdings[0].account").value(ACCOUNT))
                .andExpect(jsonPath("$.holdings[0].costBasis").value(1500.0))
                .andExpect(jsonPath("$.holdings[0].unrealizedPnlPercent").value(closeTo(33.333, 0.001)))
                .andExpect(jsonPath("$.holdings[0].id").value(7))
                .andExpect(jsonPath("$.holdings[0].conId").value(265598))
                .andExpect(jsonPath("$.holdings[0].sector").value("Technology"))
                .andExpect(jsonPath("$.holdings[0].status").value("OPEN"))
                .andExpect(jsonPath("$.holdings[0].firstBuyDate").value("2024-03-14"))
                .andExpect(jsonPath("$.holdings[0].lastSellDate").value(nullValue()))
                .andExpect(jsonPath("$.holdings[0].holdingDays").value(920))
                .andExpect(jsonPath("$.holdings[0].trades[0].id").value(1))
                .andExpect(jsonPath("$.holdings[0].trades[0].tradeDate").value("2024-03-14"))
                .andExpect(jsonPath("$.holdings[0].trades[0].side").value("BUY"))
                .andExpect(jsonPath("$.holdings[0].trades[0].quantity").value(10))
                .andExpect(jsonPath("$.holdings[0].trades[0].price").value(150.0))
                .andExpect(jsonPath("$.holdings[0].trades[0].note").value("Initial position"))
                .andExpect(jsonPath("$.holdings[0].trades[0].commission").value(5.0))
                .andExpect(jsonPath("$.holdings[0].trades[0].investorId").value(ACCOUNT_OWNER_ID))
                .andExpect(jsonPath("$.holdings[0].warnings").value(empty()))
                .andExpect(jsonPath("$.holdings[0].investorQuantities[0].investorId").value(ACCOUNT_OWNER_ID))
                .andExpect(jsonPath("$.holdings[0].investorQuantities[0].quantity").value(4))
                .andExpect(jsonPath("$.holdings[0].investorQuantities[0].sharesValue").value(800))
                .andExpect(jsonPath("$.holdings[0].investorQuantities[0].sharesCost").value(600))
                .andExpect(jsonPath("$.holdings[0].investorQuantities[0].unrealizedPnl").value(200))
                .andExpect(jsonPath("$.holdings[0].investorQuantities[0].unrealizedPnlPercent")
                        .value(closeTo(33.333, 0.001)))
                .andExpect(jsonPath("$.holdings[0].investorQuantities[1].investorId").value(OTHER_INVESTOR_ID))
                .andExpect(jsonPath("$.holdings[0].investorQuantities[1].quantity").value(6))
                .andExpect(jsonPath("$.holdings[0].investorQuantities[1].sharesValue").value(1200))
                .andExpect(jsonPath("$.holdings[0].investorQuantities[1].sharesCost").value(900))
                .andExpect(jsonPath("$.holdings[0].investorQuantities[1].unrealizedPnl").value(300))
                .andExpect(jsonPath("$.holdings[0].investorQuantities[1].unrealizedPnlPercent")
                        .value(closeTo(33.333, 0.001)))
                .andExpect(jsonPath("$.holdings[0].momentum.asOf").value("2026-10-06"))
                .andExpect(jsonPath("$.holdings[0].momentum.lastClose").value(175.0))
                .andExpect(jsonPath("$.holdings[0].momentum.sma20").value(170.0))
                .andExpect(jsonPath("$.holdings[0].momentum.sma50").value(160.0))
                .andExpect(jsonPath("$.holdings[0].momentum.sma200").value(150.0))
                .andExpect(jsonPath("$.holdings[0].momentum.high20").value(200.0))
                .andExpect(jsonPath("$.holdings[0].momentum.oneMonthReturnPercent").value(4.2))
                .andExpect(jsonPath("$.holdings[0].momentum.spyOneMonthReturnPercent").value(2.1))
                .andExpect(jsonPath("$.holdings[0].momentum.aboveSma20").value(true))
                .andExpect(jsonPath("$.holdings[0].momentum.aboveSma50").value(true))
                .andExpect(jsonPath("$.holdings[0].momentum.sma50AboveSma200").value(true))
                .andExpect(jsonPath("$.holdings[0].momentum.nearHigh").value(false))
                .andExpect(jsonPath("$.holdings[0].momentum.beatsSpy").value(true))
                .andExpect(jsonPath("$.holdings[0].momentum.percentBelowHigh").value(12.5))
                .andExpect(jsonPath("$.holdings[0].momentum.score").value(4))
                .andExpect(jsonPath("$.holdings[0].momentum.label").value("STRONG"))
                .andExpect(jsonPath("$.holdings[0].momentum.firstCloseDate").value("2025-10-07"))
                .andExpect(jsonPath("$.holdings[0].momentum.high52Weeks").value(210.0))
                .andExpect(jsonPath("$.holdings[0].momentum.yearReturnPercent").value(30.0))
                .andExpect(jsonPath("$.holdings[0].momentum.maxDrawdownPercent").value(18.0))
                .andExpect(jsonPath("$.holdings[0].momentum.monthsInMarket").value(12))
                .andExpect(jsonPath("$.holdings[0].momentum.percentBelowHigh52Weeks").value(16.666));
    }

    @Test
    void servesTheInvestorsWithTheFieldNamesTheUiExpects() throws Exception {
        PortfolioResponse withInvestors = new PortfolioResponse(ACCOUNT, AS_OF, 100_000.0, 40_000.0, List.of(),
                List.of(), List.of(accountOwner(), otherInvestor()), null);
        given(portfolioReadService.currentPortfolio()).willReturn(Optional.of(withInvestors));

        mockMvc.perform(get("/api/portfolio"))
                .andExpect(jsonPath("$.investors[0].id").value(ACCOUNT_OWNER_ID))
                .andExpect(jsonPath("$.investors[0].name").value("Me"))
                .andExpect(jsonPath("$.investors[0].accountOwner").value(true))
                .andExpect(jsonPath("$.investors[0].depositsMinusWithdrawals").value(nullValue()))
                .andExpect(jsonPath("$.investors[0].realizedPnlByCurrency.USD").value(500))
                .andExpect(jsonPath("$.investors[0].realizedPnlByCurrency.HKD").value(950))
                .andExpect(jsonPath("$.investors[0].cashMovements").value(empty()))
                .andExpect(jsonPath("$.investors[1].accountOwner").value(false))
                .andExpect(jsonPath("$.investors[1].depositsMinusWithdrawals").value(30000))
                .andExpect(jsonPath("$.investors[1].cash").value(27120))
                .andExpect(jsonPath("$.investors[1].sharesValue").value(4320))
                .andExpect(jsonPath("$.investors[1].totalValue").value(31440))
                .andExpect(jsonPath("$.investors[1].sharesCost").value(2880))
                .andExpect(jsonPath("$.investors[1].unrealizedPnl").value(1440))
                .andExpect(jsonPath("$.investors[1].unrealizedPnlPercent").value(50))
                .andExpect(jsonPath("$.investors[1].realizedPnlByCurrency").isEmpty())
                .andExpect(jsonPath("$.investors[1].totalPnl").value(1440))
                .andExpect(jsonPath("$.investors[1].cashMovements[0].id").value(1))
                .andExpect(jsonPath("$.investors[1].cashMovements[0].movementDate").value("2026-01-10"))
                .andExpect(jsonPath("$.investors[1].cashMovements[0].type").value("DEPOSIT"))
                .andExpect(jsonPath("$.investors[1].cashMovements[0].amount").value(30000))
                .andExpect(jsonPath("$.investors[1].cashMovements[0].note").value(nullValue()))
                .andExpect(jsonPath("$.investors[1].warnings[0].type").value("NEGATIVE_CASH"))
                .andExpect(jsonPath("$.investors[1].warnings[0].message").value(NEGATIVE_CASH_MESSAGE));
    }

    @Test
    void servesEachWarningWithItsTypeAndMessage() throws Exception {
        given(portfolioReadService.currentPortfolio()).willReturn(Optional.of(portfolioWith(withoutCostData())));

        mockMvc.perform(get("/api/portfolio"))
                .andExpect(jsonPath("$.holdings[0].warnings[0].type").value("NO_TRADES_LOGGED"))
                .andExpect(jsonPath("$.holdings[0].warnings[0].message").value(NO_TRADES_MESSAGE));
    }

    @Test
    void writesAsOfAsAnIsoString() throws Exception {
        given(portfolioReadService.currentPortfolio()).willReturn(Optional.of(portfolioWith()));

        mockMvc.perform(get("/api/portfolio"))
                .andExpect(jsonPath("$.asOf").value("2026-09-19T08:05:00Z"));
    }

    @Test
    void keepsFiguresIbDidNotReportInTheJsonAsNull() throws Exception {
        PortfolioResponse withoutFigures = new PortfolioResponse(ACCOUNT, AS_OF, null, null,
                List.of(withoutCostData()), List.of(), List.of(), null);
        given(portfolioReadService.currentPortfolio()).willReturn(Optional.of(withoutFigures));

        mockMvc.perform(get("/api/portfolio"))
                .andExpect(jsonPath("$.netLiquidation").value(nullValue()))
                .andExpect(jsonPath("$.totalCashValue").value(nullValue()))
                .andExpect(jsonPath("$.holdings[0].position").value(5.0))
                .andExpect(jsonPath("$.holdings[0].averageCost").value(nullValue()))
                .andExpect(jsonPath("$.holdings[0].costBasis").value(nullValue()))
                .andExpect(jsonPath("$.holdings[0].unrealizedPnlPercent").value(nullValue()))
                .andExpect(jsonPath("$.holdings[0].sector").value(nullValue()))
                .andExpect(jsonPath("$.holdings[0].industry").value(nullValue()))
                .andExpect(jsonPath("$.holdings[0].firstBuyDate").value(nullValue()))
                .andExpect(jsonPath("$.holdings[0].holdingDays").value(nullValue()))
                .andExpect(jsonPath("$.holdings[0].trades").value(empty()))
                .andExpect(jsonPath("$.holdings[0].momentum").value(nullValue()))
                .andExpect(jsonPath("$.holdings[0].analysis").value(nullValue()))
                .andExpect(jsonPath("$.holdings[0].signal").value(nullValue()))
                .andExpect(jsonPath("$.holdings[0].analystTarget.medianTarget").value(nullValue()))
                .andExpect(jsonPath("$.holdings[0].analystTarget.upsidePercent").value(nullValue()))
                .andExpect(jsonPath("$.holdings[0].analystTarget.latestTargetOfEachFirm").value(empty()))
                .andExpect(jsonPath("$.holdings[0].companyInfo").value(nullValue()))
                .andExpect(jsonPath("$.estimatedAnalysisCost").value(nullValue()));
    }

    /**
     * What a scanned stock has, on a holding too (MY_HOLDINGS_TODO.md, session 2): the analysts' target from Dow Jones,
     * Finnhub's next report, figures and the risk signs they raise — together in {@code companyInfo}, as a scanned
     * stock has them (session 3) —, and IB's two words for the company. Finnhub's records go into the JSON as they are.
     */
    @Test
    void servesWhatAScannedStockHasWithTheFieldNamesTheUiExpects() throws Exception {
        PortfolioResponse withApple = new PortfolioResponse(ACCOUNT, AS_OF, 100_000.0, 25_000.0, List.of(apple()),
                List.of(), List.of(), null);
        given(portfolioReadService.currentPortfolio()).willReturn(Optional.of(withApple));

        mockMvc.perform(get("/api/portfolio"))
                .andExpect(jsonPath("$.holdings[0].analystTarget.medianTarget").value(240.0))
                .andExpect(jsonPath("$.holdings[0].analystTarget.upsidePercent").value(20.0))
                .andExpect(jsonPath("$.holdings[0].analystTarget.hasEnoughUpside").value(true))
                .andExpect(jsonPath("$.holdings[0].analystTarget.firmCount").value(3))
                .andExpect(jsonPath("$.holdings[0].analystTarget.latestTargetOfEachFirm[0].publishedAt")
                        .value("2026-09-15T13:05:00"))
                .andExpect(jsonPath("$.holdings[0].analystTarget.latestTargetOfEachFirm[0].firm").value("Firm A"))
                .andExpect(jsonPath("$.holdings[0].analystTarget.latestTargetOfEachFirm[0].priceTarget").value(250.0))
                .andExpect(jsonPath("$.holdings[0].analystTarget.latestTargetOfEachFirm[0].previousPriceTarget")
                        .value(220.0))
                .andExpect(jsonPath("$.holdings[0].analystTarget.latestTargetOfEachFirm[1].previousPriceTarget")
                        .value(nullValue()))
                .andExpect(jsonPath("$.holdings[0].analystTarget.latestTargetOfEachFirm[0].headline")
                        .value("Apple Price Target Raised to $250.00/Share From $220.00 by Firm A"))
                .andExpect(jsonPath("$.holdings[0].companyInfo.answeredBy").value("Finviz"))
                .andExpect(jsonPath("$.holdings[0].companyInfo.answeredAt").value("2026-10-06T20:30:00Z"))
                .andExpect(jsonPath("$.holdings[0].companyInfo.nextEarningsDate.date").value("2026-09-30"))
                .andExpect(jsonPath("$.holdings[0].companyInfo.nextEarningsDate.hour").value("amc"))
                .andExpect(jsonPath("$.holdings[0].companyInfo.reportsWithin14Days").value(true))
                .andExpect(jsonPath("$.holdings[0].companyInfo.companyFacts.revenueGrowthPercent").value(6.0))
                .andExpect(jsonPath("$.holdings[0].companyInfo.companyFacts.netMarginPercent").value(25.0))
                .andExpect(jsonPath("$.holdings[0].companyInfo.companyFacts.debtToEquity").value(1.5))
                .andExpect(jsonPath("$.holdings[0].companyInfo.companyFacts.peRatio").value(55.0))
                .andExpect(jsonPath("$.holdings[0].companyInfo.riskSigns[0]").value("EXPENSIVE"))
                .andExpect(jsonPath("$.holdings[0].sector").value("Technology"))
                .andExpect(jsonPath("$.holdings[0].industry").value("Computers"));
    }

    /**
     * A holding's split and the trade it translated (STOCK_SPLITS_TODO.md): the trade itself stays as typed, its
     * translation comes beside it by its id.
     */
    @Test
    void servesASplitAndTheTradeItTranslatedWithTheFieldNamesTheUiExpects() throws Exception {
        PortfolioResponse withASplit = new PortfolioResponse(ACCOUNT, AS_OF, 100_000.0, 25_000.0,
                List.of(heldThroughASplit()), List.of(), List.of(), null);
        given(portfolioReadService.currentPortfolio()).willReturn(Optional.of(withASplit));

        mockMvc.perform(get("/api/portfolio"))
                .andExpect(jsonPath("$.holdings[0].stockSplits[0].splitDay").value("2026-03-10"))
                .andExpect(jsonPath("$.holdings[0].stockSplits[0].sharesBeforeTheSplit").value(1))
                .andExpect(jsonPath("$.holdings[0].stockSplits[0].sharesAfterTheSplit").value(4))
                .andExpect(jsonPath("$.holdings[0].trades[0].quantity").value(10))
                .andExpect(jsonPath("$.holdings[0].trades[0].price").value(400))
                .andExpect(jsonPath("$.holdings[0].translatedTrades[0].tradeId").value(11))
                .andExpect(jsonPath("$.holdings[0].translatedTrades[0].quantity").value(40))
                .andExpect(jsonPath("$.holdings[0].translatedTrades[0].price").value(100));
    }

    /** What the Analyze buttons quote before a paid run: the average cost of one stock's analysis. */
    @Test
    void servesTheEstimatedAnalysisCostWithTheFieldNamesTheUiExpects() throws Exception {
        EstimatedAnalysisCostResponse estimate =
                new EstimatedAnalysisCostResponse(new BigDecimal("0.0412"), new BigDecimal("5.0000"), 7);
        PortfolioResponse withEstimate = new PortfolioResponse(ACCOUNT, AS_OF, 100_000.0, 25_000.0, List.of(),
                List.of(), List.of(), estimate);
        given(portfolioReadService.currentPortfolio()).willReturn(Optional.of(withEstimate));

        mockMvc.perform(get("/api/portfolio"))
                .andExpect(jsonPath("$.estimatedAnalysisCost.costUsdPerStock").value(closeTo(0.0412, 1e-9)))
                .andExpect(jsonPath("$.estimatedAnalysisCost.tavilyCreditsPerStock").value(closeTo(5.0, 1e-9)))
                .andExpect(jsonPath("$.estimatedAnalysisCost.basedOnAnalyses").value(7));
    }

    /**
     * The analysis and the dot (AI_ANALYSIS_TODO.md, 2.4). The records of Claude's answer and the chosen consensus go
     * into the JSON as they are.
     */
    @Test
    void servesTheAnalysisWithTheFieldNamesTheUiExpects() throws Exception {
        given(portfolioReadService.currentPortfolio()).willReturn(Optional.of(portfolioWith(apple())));

        mockMvc.perform(get("/api/portfolio"))
                .andExpect(jsonPath("$.holdings[0].signal").value("YELLOW"))
                .andExpect(jsonPath("$.holdings[0].analysis.analyzedAt").value("2026-10-09T07:30:00Z"))
                .andExpect(jsonPath("$.holdings[0].analysis.model").value("claude-sonnet-5-5"))
                .andExpect(jsonPath("$.holdings[0].analysis.consensus.rating").value("BUY"))
                .andExpect(jsonPath("$.holdings[0].analysis.consensus.analystCount").value(48))
                .andExpect(jsonPath("$.holdings[0].analysis.consensus.averageTarget").value(328.22))
                .andExpect(jsonPath("$.holdings[0].analysis.consensus.targetUpsidePercent").value(64.11))
                .andExpect(jsonPath("$.holdings[0].analysis.consensus.sourceUrl").value(FINANCHILL))
                .andExpect(jsonPath("$.holdings[0].analysis.consensus.targetLow").value(328.09))
                .andExpect(jsonPath("$.holdings[0].analysis.consensus.targetHigh").value(340.02))
                .andExpect(jsonPath("$.holdings[0].analysis.consensus.sourceCount").value(4))
                .andExpect(jsonPath("$.holdings[0].analysis.consensusBySource[0].sourceUrl").value(FINANCHILL))
                .andExpect(jsonPath("$.holdings[0].analysis.consensusBySource[0].publishedDate").value("2026-10-05"))
                .andExpect(jsonPath("$.holdings[0].analysis.consensusBySource[0].analystCount").value(48))
                .andExpect(jsonPath("$.holdings[0].analysis.consensusBySource[0].ratingCounts.strongBuy").value(0))
                .andExpect(jsonPath("$.holdings[0].analysis.consensusBySource[0].ratingCounts.buy").value(30))
                .andExpect(jsonPath("$.holdings[0].analysis.consensusBySource[0].ratingCounts.hold").value(16))
                .andExpect(jsonPath("$.holdings[0].analysis.consensusBySource[0].ratingCounts.sell").value(2))
                .andExpect(jsonPath("$.holdings[0].analysis.consensusBySource[0].ratingCounts.strongSell").value(0))
                .andExpect(jsonPath("$.holdings[0].analysis.consensusBySource[0].averageTarget").value(328.22))
                .andExpect(jsonPath("$.holdings[0].analysis.consensusBySource[0].ratingLabel").value("BUY"))
                .andExpect(jsonPath("$.holdings[0].analysis.analystTrend").value("DETERIORATING"))
                .andExpect(jsonPath("$.holdings[0].analysis.raisedTargetCount").value(0))
                .andExpect(jsonPath("$.holdings[0].analysis.loweredTargetCount").value(1))
                .andExpect(jsonPath("$.holdings[0].analysis.recentActions[0].date").value("2026-10-02"))
                .andExpect(jsonPath("$.holdings[0].analysis.recentActions[0].firm").value("Some Firm"))
                .andExpect(jsonPath("$.holdings[0].analysis.recentActions[0].action").value("TARGET_LOWERED"))
                .andExpect(jsonPath("$.holdings[0].analysis.recentActions[0].fromRating").value("Overweight"))
                .andExpect(jsonPath("$.holdings[0].analysis.recentActions[0].toRating").value("Overweight"))
                .andExpect(jsonPath("$.holdings[0].analysis.recentActions[0].previousPriceTarget").value(360.0))
                .andExpect(jsonPath("$.holdings[0].analysis.recentActions[0].priceTarget").value(355.0))
                .andExpect(jsonPath("$.holdings[0].analysis.recentActions[0].url")
                        .value("https://example.com/action"))
                .andExpect(jsonPath("$.holdings[0].analysis.recentActions[0].sourcePublishedDate").value("2026-09-18"))
                .andExpect(jsonPath("$.holdings[0].analysis.headlines[0].date").value("2026-10-07"))
                .andExpect(jsonPath("$.holdings[0].analysis.headlines[0].title").value("Apple unveils a new product"))
                .andExpect(jsonPath("$.holdings[0].analysis.headlines[0].source").value("Reuters"))
                .andExpect(jsonPath("$.holdings[0].analysis.headlines[0].url").value("https://example.com/news"))
                .andExpect(jsonPath("$.holdings[0].analysis.sentiment").value("NEUTRAL"))
                .andExpect(jsonPath("$.holdings[0].analysis.sentimentReason")
                        .value("Product news without surprises."))
                .andExpect(jsonPath("$.holdings[0].analysis.moveReason.reason")
                        .value("The new product lifted the shares."))
                .andExpect(jsonPath("$.holdings[0].analysis.moveReason.title").value("Apple unveils a new product"))
                .andExpect(jsonPath("$.holdings[0].analysis.moveReason.url").value("https://example.com/news"))
                .andExpect(jsonPath("$.holdings[0].analysis.newsEvents[0].type").value("PRODUCT_LAUNCH"))
                .andExpect(jsonPath("$.holdings[0].analysis.newsEvents[0].magnitude").value(nullValue()))
                .andExpect(jsonPath("$.holdings[0].analysis.newsEvents[0].summary")
                        .value("Apple unveiled a new product."))
                .andExpect(jsonPath("$.holdings[0].analysis.newsEvents[0].title").value("Apple unveils a new product"))
                .andExpect(jsonPath("$.holdings[0].analysis.newsEvents[0].url").value("https://example.com/news"))
                .andExpect(jsonPath("$.holdings[0].analysis.newsAnsweredBy").value("Finviz"));
    }

    @Test
    void servesClosedPositionsWithTheFieldNamesTheUiExpects() throws Exception {
        PortfolioResponse withClosedPositions = new PortfolioResponse(ACCOUNT, AS_OF, 100_000.0, 25_000.0, List.of(),
                List.of(appleBoughtAndSold(), microsoftSoldMoreThanBought(), teslaEnteredByHand()), List.of(),
                null);
        given(portfolioReadService.currentPortfolio()).willReturn(Optional.of(withClosedPositions));

        mockMvc.perform(get("/api/portfolio"))
                .andExpect(jsonPath("$.closedPositions[0].source").value("TRADES"))
                .andExpect(jsonPath("$.closedPositions[0].holdingId").value(7))
                .andExpect(jsonPath("$.closedPositions[0].manualPositionId").value(nullValue()))
                .andExpect(jsonPath("$.closedPositions[0].remainingQuantity").value(0))
                .andExpect(jsonPath("$.closedPositions[0].trades[0].side").value("BUY"))
                .andExpect(jsonPath("$.closedPositions[0].trades[1].side").value("SELL"))
                .andExpect(jsonPath("$.closedPositions[0].trades[1].price").value(180.0))
                .andExpect(jsonPath("$.closedPositions[0].symbol").value("AAPL"))
                .andExpect(jsonPath("$.closedPositions[0].currency").value("USD"))
                .andExpect(jsonPath("$.closedPositions[0].sector").value("Technology"))
                .andExpect(jsonPath("$.closedPositions[0].openDate").value("2024-03-01"))
                .andExpect(jsonPath("$.closedPositions[0].closeDate").value("2025-06-01"))
                .andExpect(jsonPath("$.closedPositions[0].holdingDays").value(457))
                .andExpect(jsonPath("$.closedPositions[0].quantity").value(10))
                .andExpect(jsonPath("$.closedPositions[0].averageBuyPrice").value(150.0))
                .andExpect(jsonPath("$.closedPositions[0].averageSellPrice").value(180.0))
                .andExpect(jsonPath("$.closedPositions[0].realizedPnl").value(290.0))
                .andExpect(jsonPath("$.closedPositions[0].realizedPnlPercent").value(closeTo(19.333, 0.001)))
                .andExpect(jsonPath("$.closedPositions[0].warning").value(nullValue()))
                .andExpect(jsonPath("$.closedPositions[0].commissions").value(10.0))
                .andExpect(jsonPath("$.closedPositions[0].note").value(nullValue()))
                .andExpect(jsonPath("$.closedPositions[0].investorId").value(ACCOUNT_OWNER_ID))
                .andExpect(jsonPath("$.closedPositions[1].warning").value(SOLD_TOO_MANY))
                .andExpect(jsonPath("$.closedPositions[1].sector").value(nullValue()))
                .andExpect(jsonPath("$.closedPositions[1].averageBuyPrice").value(400.0))
                .andExpect(jsonPath("$.closedPositions[1].realizedPnl").value(nullValue()))
                .andExpect(jsonPath("$.closedPositions[1].realizedPnlPercent").value(nullValue()))
                .andExpect(jsonPath("$.closedPositions[2].source").value("MANUAL"))
                .andExpect(jsonPath("$.closedPositions[2].holdingId").value(nullValue()))
                .andExpect(jsonPath("$.closedPositions[2].manualPositionId").value(3))
                .andExpect(jsonPath("$.closedPositions[2].note").value("Sold before PortfolioBoss"))
                .andExpect(jsonPath("$.closedPositions[2].remainingQuantity").value(2));
    }

    @Test
    void acceptsOnlyGet() throws Exception {
        mockMvc.perform(post("/api/portfolio")).andExpect(status().isMethodNotAllowed());
        mockMvc.perform(put("/api/portfolio")).andExpect(status().isMethodNotAllowed());
        mockMvc.perform(delete("/api/portfolio")).andExpect(status().isMethodNotAllowed());
    }

    private PortfolioResponse portfolioWith(HoldingResponse... holdings) {
        return new PortfolioResponse(ACCOUNT, AS_OF, 100_000.0, 25_000.0, List.of(holdings), List.of(), List.of(),
                null);
    }

    /** 10 bought at 150 and sold at 180, $5 commission on each: +290, or +19.33%. */
    private ClosedPositionResponse appleBoughtAndSold() {
        TradeResponse buy = new TradeResponse(1, LocalDate.of(2024, 3, 1), TradeSide.BUY, new BigDecimal("10"),
                new BigDecimal("150.00"), null, new BigDecimal("5"), ACCOUNT_OWNER_ID);
        TradeResponse sell = new TradeResponse(2, LocalDate.of(2025, 6, 1), TradeSide.SELL, new BigDecimal("10"),
                new BigDecimal("180.00"), null, new BigDecimal("5"), ACCOUNT_OWNER_ID);
        return new ClosedPositionResponse(7L, "AAPL", "USD", "Technology", LocalDate.of(2024, 3, 1),
                LocalDate.of(2025, 6, 1), 457, new BigDecimal("10"), new BigDecimal("150.00"), new BigDecimal("180.00"),
                new BigDecimal("290.00"), new BigDecimal("19.33333333333333"), null, new BigDecimal("10"),
                ClosedPositionSource.TRADES, null, null, BigDecimal.ZERO, List.of(buy, sell), ACCOUNT_OWNER_ID);
    }

    /** 5 bought at 400 and 7 sold at 420, with no sector: more sold than bought, so no realized P&amp;L. */
    private ClosedPositionResponse microsoftSoldMoreThanBought() {
        return new ClosedPositionResponse(8L, "MSFT", "USD", null, LocalDate.of(2025, 1, 1), LocalDate.of(2025, 2, 1),
                31, new BigDecimal("7"), new BigDecimal("400"), new BigDecimal("420"), null, null, SOLD_TOO_MANY,
                new BigDecimal("10"),
                ClosedPositionSource.TRADES, null, null, BigDecimal.ZERO, List.of(), ACCOUNT_OWNER_ID);
    }

    /** A manual position sold in part: no holding, an id of its own, a note, and 2 shares still held. */
    private ClosedPositionResponse teslaEnteredByHand() {
        return new ClosedPositionResponse(null, "TSLA", "USD", null, LocalDate.of(2022, 1, 10),
                LocalDate.of(2023, 5, 1), 476, new BigDecimal("5"), new BigDecimal("300"), new BigDecimal("310"),
                new BigDecimal("40"), new BigDecimal("2.666666666666667"), null, new BigDecimal("10"),
                ClosedPositionSource.MANUAL, 3L, "Sold before PortfolioBoss", new BigDecimal("2"), List.of(),
                OTHER_INVESTOR_ID);
    }

    /**
     * Bought once, never sold — still OPEN, so holdingDays counts to a made-up snapshot date. 4 of the 10 are the
     * account owner's, 6 the other investor's — bought at 150, now worth 200 each.
     */
    private HoldingResponse apple() {
        TradeResponse buy = new TradeResponse(1, LocalDate.of(2024, 3, 14), TradeSide.BUY,
                new BigDecimal("10"), new BigDecimal("150.00"), "Initial position", new BigDecimal("5"),
                ACCOUNT_OWNER_ID);
        List<InvestorQuantityResponse> investorQuantities = List.of(
                new InvestorQuantityResponse(ACCOUNT_OWNER_ID, new BigDecimal("4"), new BigDecimal("800"),
                        new BigDecimal("600"), new BigDecimal("200"), new BigDecimal("33.33333333333333")),
                new InvestorQuantityResponse(OTHER_INVESTOR_ID, new BigDecimal("6"), new BigDecimal("1200"),
                        new BigDecimal("900"), new BigDecimal("300"), new BigDecimal("33.33333333333333")));
        // four of the five checks hold: 12.5% below the 20-day high; a full year, 30% up, 18% at its worst
        MomentumResponse momentum = new MomentumResponse(LocalDate.of(2026, 10, 6), 175.0, 170.0, 160.0, 150.0, 200.0,
                4.2, 2.1, true, true, true, false, true, 12.5, 4, MomentumLabel.STRONG,
                LocalDate.of(2025, 10, 7), 210.0, 30.0, 18.0, 12, 16.666);
        return new HoldingResponse("AAPL", "STK", "USD", 10.0, 150.0, 200.0, 2000.0, 500.0, 25.0, ACCOUNT,
                1500.0, 33.333, 7, 265598, "Technology", HoldingStatus.OPEN,
                LocalDate.of(2024, 3, 14), null, 920L, List.of(buy), List.of(), investorQuantities, momentum,
                appleAnalysis(), HoldingSignal.YELLOW, appleAnalystTarget(), appleCompanyInfo(), "Computers", List.of(),
                List.of());
    }

    /** Made-up figures from Finviz: a P/E above 50 raises the one sign, and the report is 0–14 days away. */
    private CompanyInfoResponse appleCompanyInfo() {
        return new CompanyInfoResponse("Finviz", Instant.parse("2026-10-06T20:30:00Z"),
                new EarningsDate(LocalDate.of(2026, 9, 30), "amc"), true, new CompanyFacts(6.0, 25.0, 1.5, 55.0),
                List.of(RiskSign.EXPENSIVE));
    }

    /** Three made-up firms' targets — 230, 240 and 250 —: a median of 240, 20% above the price of 200. */
    private AnalystTargetResponse appleAnalystTarget() {
        List<AnalystPriceTarget> latestTargetOfEachFirm = List.of(
                new AnalystPriceTarget(LocalDateTime.of(2026, 9, 15, 13, 5), "Firm A", 250.0, 220.0,
                        "Apple Price Target Raised to $250.00/Share From $220.00 by Firm A"),
                new AnalystPriceTarget(LocalDateTime.of(2026, 9, 2, 8, 30), "Firm B", 240.0, null,
                        "Apple Price Target Announced at $240.00/Share by Firm B"),
                new AnalystPriceTarget(LocalDateTime.of(2026, 8, 20, 9, 0), "Firm C", 230.0, 230.0,
                        "Apple Price Target Maintained With a $230.00/Share by Firm C"));
        return new AnalystTargetResponse(240.0, 20.0, true, 3, latestTargetOfEachFirm);
    }

    /** Made-up figures, one of each part, to pin the shape: one source, one analyst action, one headline. */
    private StockAnalysisResponse appleAnalysis() {
        SourceConsensus financhill = new SourceConsensus(FINANCHILL, LocalDate.of(2026, 10, 5), 48,
                new RatingCounts(0, 30, 16, 2, 0), 328.22, AnalystRating.BUY);
        AnalystAction targetLowered = new AnalystAction(LocalDate.of(2026, 10, 2), "Some Firm",
                AnalystActionType.TARGET_LOWERED, "Overweight", "Overweight", 360.0, 355.0,
                "https://example.com/action", LocalDate.of(2026, 9, 18));
        Headline headline = new Headline(LocalDate.of(2026, 10, 7), "Apple unveils a new product", "Reuters",
                "https://example.com/news");
        return new StockAnalysisResponse(Instant.parse("2026-10-09T07:30:00Z"), "claude-sonnet-5-5",
                new AnalystConsensus(AnalystRating.BUY, 48, 328.22, 64.11, FINANCHILL, 328.09, 340.02, 4),
                List.of(financhill), AnalystTrend.DETERIORATING, List.of(targetLowered), List.of(headline),
                Sentiment.NEUTRAL, "Product news without surprises.", 0, 1,
                new MoveReason("The new product lifted the shares.", "Apple unveils a new product",
                        "https://example.com/news"),
                List.of(new NewsEvent(NewsEventType.PRODUCT_LAUNCH, null, "Apple unveiled a new product.",
                        "Apple unveils a new product", "https://example.com/news")),
                "Finviz");
    }

    /** 10 made-up shares bought at $400, then a split of 4 for 1: IB's 40 shares, the buy translated to 40 at $100. */
    private HoldingResponse heldThroughASplit() {
        TradeResponse buy = new TradeResponse(11, LocalDate.of(2026, 1, 5), TradeSide.BUY, new BigDecimal("10"),
                new BigDecimal("400"), null, new BigDecimal("5"), ACCOUNT_OWNER_ID);
        return new HoldingResponse("WXYZ", "STK", "USD", 40.0, 100.125, 110.0, 4400.0, 395.0, 0.0, ACCOUNT,
                4005.0, 9.863, 9, 123456, null, HoldingStatus.OPEN, LocalDate.of(2026, 1, 5), null, 64L, List.of(buy),
                List.of(), List.of(), null, null, null, new AnalystTargetResponse(null, null, false, 0, List.of()),
                null, null, List.of(new StockSplitResponse(LocalDate.of(2026, 3, 10), 1, 4)),
                List.of(new TranslatedTradeResponse(11, new BigDecimal("40"), new BigDecimal("100"))));
    }

    /** IB sent a position but no cost or price figures for it, no sector and no trades entered. */
    private HoldingResponse withoutCostData() {
        HoldingWarning noTrades = new HoldingWarning(HoldingWarningType.NO_TRADES_LOGGED, NO_TRADES_MESSAGE);
        return new HoldingResponse("MSFT", "STK", "USD", 5.0, null, null, null, null, 0.0, ACCOUNT,
                null, null, 8, 272093, null, HoldingStatus.OPEN, null, null, null, List.of(), List.of(noTrades),
                List.of(), null, null, null, new AnalystTargetResponse(null, null, false, 0, List.of()), null, null, List.of(),
                List.of());
    }

    /** The account owner of INVESTORS_TODO.md's example, with a realized P&amp;L in two currencies. */
    private InvestorResponse accountOwner() {
        return new InvestorResponse(ACCOUNT_OWNER_ID, "Me", true, null, new BigDecimal("12880"),
                new BigDecimal("55680"), new BigDecimal("68560"), new BigDecimal("47120"), new BigDecimal("8560"),
                new BigDecimal("18.16638370118846"), Map.of("USD", new BigDecimal("500"), "HKD", new BigDecimal("950")),
                new BigDecimal("9060"), List.of(), List.of());
    }

    /** The other investor of the example — with a made-up warning, to pin its shape. */
    private InvestorResponse otherInvestor() {
        CashMovementResponse deposit = new CashMovementResponse(1, LocalDate.of(2026, 1, 10),
                CashMovementType.DEPOSIT, new BigDecimal("30000"), null);
        InvestorWarning negativeCash = new InvestorWarning(InvestorWarningType.NEGATIVE_CASH, NEGATIVE_CASH_MESSAGE);
        return new InvestorResponse(OTHER_INVESTOR_ID, "Avi", false, new BigDecimal("30000"), new BigDecimal("27120"),
                new BigDecimal("4320"), new BigDecimal("31440"), new BigDecimal("2880"), new BigDecimal("1440"),
                new BigDecimal("50"), Map.of(), new BigDecimal("1440"), List.of(deposit), List.of(negativeCash));
    }
}
