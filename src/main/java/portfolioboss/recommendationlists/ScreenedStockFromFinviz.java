package portfolioboss.recommendationlists;

import portfolioboss.model.recommendations.ScreenedStock;
import portfolioboss.sources.finviz.FinvizStock;

/**
 * A row of Finviz as the app keeps it (RECOMMENDATIONS_FINVIZ_TODO.md, decision 4: the rest of the app never sees
 * Finviz's record): the same figures, the symbol as IB writes it. The lists' download and the followed stocks' refresh
 * (session 5) read Finviz's rows the same way.
 */
public record ScreenedStockFromFinviz(FinvizStock finvizStock) {

    public ScreenedStock screenedStock() {
        return new ScreenedStock(ibSymbol(), finvizStock.companyName(), finvizStock.sector(),
                finvizStock.industry(), finvizStock.country(), finvizStock.marketCapMillions(), finvizStock.price(),
                finvizStock.pe(), finvizStock.forwardPe(), finvizStock.peg(), finvizStock.priceToSales(),
                finvizStock.priceToBook(), finvizStock.priceToFreeCashFlow(),
                finvizStock.epsGrowthPast5YearsPercent(), finvizStock.salesGrowthPast5YearsPercent(),
                finvizStock.salesGrowthQuarterOverQuarterPercent(), finvizStock.grossMarginPercent(),
                finvizStock.operatingMarginPercent(), finvizStock.netProfitMarginPercent(), finvizStock.debtToEquity(),
                finvizStock.latestOrNextEarningsDate(), finvizStock.analystTargetPrice(),
                finvizStock.analystRecommendation());
    }

    /** Finviz writes a share class with a "-" where IB writes a space: "BRK-B", "BRK B". */
    public String ibSymbol() {
        return finvizStock.symbol().replace('-', ' ');
    }
}
