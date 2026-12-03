import type { CompanyInfo, EarningsDate, Momentum, StockAnalysis } from './portfolio';

/**
 * What `GET /api/recommendation-lists` answers — the Recommendations page's three lists from Finviz
 * (RECOMMENDATIONS_FINVIZ_TODO.md, session 3ג) — mirrors the records of `api.recommendations.response` by hand: nothing
 * checks that the two agree, so a key is renamed only together with them.
 */

/** The three lists, as `model.recommendations.RecommendationList` names them. */
export type RecommendationListName = 'FAST_GROWTH' | 'SLOW_GROWTH' | 'VALUE';

/**
 * One stock of a list as the screen gave it (`model.recommendations.ScreenedStock`). Every metric is `null` when the
 * screen has none for the stock, never 0. Percents are percents (27.5 is 27.5%), ratios are ratios.
 */
export interface ScreenedStock {
  /** As IB writes it: "BRK B". */
  symbol: string;
  companyName: string | null;
  sector: string | null;
  industry: string | null;
  country: string | null;
  marketCapMillions: number | null;
  price: number | null;
  pe: number | null;
  forwardPe: number | null;
  peg: number | null;
  priceToSales: number | null;
  priceToBook: number | null;
  priceToFreeCashFlow: number | null;
  epsGrowthPast5YearsPercent: number | null;
  salesGrowthPast5YearsPercent: number | null;
  salesGrowthQuarterOverQuarterPercent: number | null;
  grossMarginPercent: number | null;
  operatingMarginPercent: number | null;
  netProfitMarginPercent: number | null;
  debtToEquity: number | null;
  /** The report the screen shows: the latest one, until Finviz shows the next. */
  latestOrNextEarningsDate: EarningsDate | null;
  /** The analysts' average price target. */
  analystTargetPrice: number | null;
  /** The analysts' average rating, from 1 (strong buy) to 5 (strong sell). */
  analystRecommendation: number | null;
}

/**
 * The name of a metric a rule is checked on: one of a `ScreenedStock`'s numbers, or the upside to the analysts' target,
 * which a `ListedStock` has beside them.
 */
export type MetricName =
  | 'marketCapMillions'
  | 'price'
  | 'pe'
  | 'forwardPe'
  | 'peg'
  | 'priceToSales'
  | 'priceToBook'
  | 'priceToFreeCashFlow'
  | 'epsGrowthPast5YearsPercent'
  | 'salesGrowthPast5YearsPercent'
  | 'salesGrowthQuarterOverQuarterPercent'
  | 'grossMarginPercent'
  | 'operatingMarginPercent'
  | 'netProfitMarginPercent'
  | 'debtToEquity'
  | 'analystTargetPrice'
  | 'upsideToTheAnalystsTargetPercent';

/** A rule as the API writes it — its numbers come from Java's constants —, and the metrics it is checked on. */
export interface RuleInWords {
  /** "Gross margin 70% or more". */
  words: string;
  /** In the order the page writes them: `pe` then `forwardPe` is "18.0 → 16.2". */
  metrics: MetricName[];
}

/** A list's recommendation rule checked on one stock: the drawer's ✓ or ✗. */
export interface RecommendationCheck extends RuleInWords {
  /** A metric the stock doesn't have fails its check. */
  passes: boolean;
}

/** An open holding a stock moves with, from their daily closes. */
export interface Correlation {
  holdingId: number;
  symbol: string;
  coefficient: number;
  /** 0.7 or more. */
  movesTogether: boolean;
}

/** One stock of a list. */
export interface ListedStock {
  /** Its row of the download: the paid analysis is asked for by it. */
  listedStockId: number;
  /** Its IB contract; `null` while TWS hasn't found the symbol — then no closes and no momentum. */
  conId: number | null;
  figures: ScreenedStock;
  /** The screen's analysts' target against its price: 29.2 is +29.2%; `null` without a target. */
  upsideToTheAnalystsTargetPercent: number | null;
  /** 1, 2 or 3 when recommended with the download; `null` when not. */
  placeAmongTheRecommendations: number | null;
  /** The other lists it is in, in their order. */
  alsoInLists: RecommendationListName[];
  /** The investors who hold some of it already; empty when nobody does. */
  heldByInvestorIds: number[];
  /** From IB's daily closes; `null` before its closes are read. */
  momentum: Momentum | null;
  /** The screen's four company figures, with the risks and the timing note worked out from them. */
  companyInfo: CompanyInfo;
  /** The open holdings it moves with most, highest first. */
  correlations: Correlation[];
  /** Its latest paid analysis, from any download; `null` while never analyzed. It counts for nothing in the pick. */
  analysis: StockAnalysis | null;
  /** Its list's recommendation rule, checked on it, in the order of `RecommendationListWithItsStocks.recommendationRule`. */
  recommendationChecks: RecommendationCheck[];
}

/** One of the three lists, its rules in words beside it. */
export interface RecommendationListWithItsStocks {
  recommendationList: RecommendationListName;
  /** How many stocks the screen passed before the list was cut to its first 40; `null` for an old download. */
  stockCountInTheScreen: number | null;
  /** The screen's filters, then the list's own rule (the value list's P/B), if it has one. */
  screenRules: RuleInWords[];
  /** "Sorted by PEG, lowest first; … Only the first 40 are kept." */
  orderInWords: string;
  /** The metric the list is sorted by: the arrow on its column. */
  sortedByMetric: MetricName;
  /** The arrow's direction: down, the highest first, or up, the lowest first. */
  sortedFromTheHighest: boolean;
  /** The checks a stock must pass to be recommended. */
  recommendationRule: RuleInWords[];
  /** In the list's order, the recommended ones among them with their place. */
  stocks: ListedStock[];
}

/** A stock marked with a star (session 5): followed, whether or not it is still in the lists. */
export interface FollowedStock {
  /** Its row: the star's second press removes it by it. */
  followedStockId: number;
  symbol: string;
  /** ISO instant of the star. */
  followedAt: string;
  /** Its price when the star was pressed; `null` when it had none. */
  priceAtTheStar: number | null;
  /** Its price now against then: 8.2 is +8.2%; `null` without one of the two. */
  changeSinceTheStarPercent: number | null;
  /** Whether the latest download has it in a list; when not, "No longer in the lists". */
  inTheLists: boolean;
  /** ISO instant its figures came: the latest download's while in the lists, its own request's after. */
  figuresDownloadedAt: string;
  /** As a list's row shows it — its first list's while in the lists; out of them, without a place or checks. */
  stock: ListedStock;
}

/** The answer of `GET /api/recommendation-lists`. */
export interface RecommendationLists {
  /** Finviz's token is set; without it the page says "Finviz is not connected". */
  finvizConnected: boolean;
  /** ISO instant of the lists shown; `null` before the first download. */
  downloadedAt: string | null;
  /** Fast growth, slow growth and value, in that order; empty before the first download. */
  lists: RecommendationListWithItsStocks[];
  /** "up to three from each list". */
  mostRecommendationsInAList: number;
  /** The stocks marked with a star, the latest star first; empty when none is. */
  followedStocks: FollowedStock[];
}
