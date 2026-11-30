import { EMPTY_VALUE, formatMoney, formatPercent, formatSignedPercentOneDecimal } from '../../lib/format';
import type { ListedStock, MetricName } from '../../types/recommendationLists';

/**
 * How the page writes each metric of a listed stock — its column's title, its name in a sentence and its number — in one
 * place, so that a table column, a check in the drawer and a pick's reason write it the same way. Which metric a rule
 * checks is the API's; how it looks is here.
 */

interface MetricWords {
  /** "Gross margin": a table column's title. */
  columnTitle: string;
  /** "gross margin": in a pick's reason line. */
  nameInASentence: string;
  format: (value: number) => string;
}

function oneDecimal(value: number): string {
  return value.toFixed(1);
}

function twoDecimals(value: number): string {
  return value.toFixed(2);
}

/** In millions of dollars: "12.9B", "950M". */
function marketCapText(millions: number): string {
  return millions >= 1000 ? `${(millions / 1000).toFixed(1)}B` : `${millions.toFixed(0)}M`;
}

export const METRIC_WORDS: Record<MetricName, MetricWords> = {
  marketCapMillions: { columnTitle: 'Market cap', nameInASentence: 'market cap', format: marketCapText },
  price: { columnTitle: 'Price', nameInASentence: 'price', format: formatMoney },
  pe: { columnTitle: 'P/E', nameInASentence: 'P/E', format: oneDecimal },
  forwardPe: { columnTitle: 'Fwd P/E', nameInASentence: 'forward P/E', format: oneDecimal },
  peg: { columnTitle: 'PEG', nameInASentence: 'PEG', format: twoDecimals },
  priceToSales: { columnTitle: 'P/S', nameInASentence: 'P/S', format: oneDecimal },
  priceToBook: { columnTitle: 'P/B', nameInASentence: 'P/B', format: twoDecimals },
  priceToFreeCashFlow: { columnTitle: 'P/FCF', nameInASentence: 'P/FCF', format: oneDecimal },
  epsGrowthPast5YearsPercent: {
    columnTitle: 'EPS 5Y',
    nameInASentence: 'EPS growth, 5 years',
    format: formatSignedPercentOneDecimal,
  },
  salesGrowthPast5YearsPercent: {
    columnTitle: 'Sales 5Y',
    nameInASentence: 'sales 5Y',
    format: formatSignedPercentOneDecimal,
  },
  salesGrowthQuarterOverQuarterPercent: {
    columnTitle: 'Sales Q/Q',
    nameInASentence: 'sales Q/Q',
    format: formatSignedPercentOneDecimal,
  },
  grossMarginPercent: { columnTitle: 'Gross margin', nameInASentence: 'gross margin', format: formatPercent },
  operatingMarginPercent: { columnTitle: 'Oper. margin', nameInASentence: 'operating margin', format: formatPercent },
  netProfitMarginPercent: { columnTitle: 'Profit margin', nameInASentence: 'profit margin', format: formatPercent },
  debtToEquity: { columnTitle: 'Debt/equity', nameInASentence: 'debt/equity', format: twoDecimals },
  analystTargetPrice: { columnTitle: 'Target', nameInASentence: 'target', format: formatMoney },
  upsideToTheAnalystsTargetPercent: {
    columnTitle: 'Target',
    nameInASentence: 'target',
    format: formatSignedPercentOneDecimal,
  },
};

/** The stock's number for a metric — the upside beside the screen's figures, the rest from them —; `null` without it. */
export function metricValueOf(stock: ListedStock, metric: MetricName): number | null {
  if (metric === 'upsideToTheAnalystsTargetPercent') return stock.upsideToTheAnalystsTargetPercent;
  return stock.figures[metric];
}

/** "85.0%", "12.9B", "—". */
export function metricText(stock: ListedStock, metric: MetricName): string {
  const value = metricValueOf(stock, metric);
  return value === null ? EMPTY_VALUE : METRIC_WORDS[metric].format(value);
}

/** A rule's metrics in their order: "71.2%", or "18.0 → 16.2" for the P/E then the forward P/E. */
export function metricsText(stock: ListedStock, metrics: MetricName[]): string {
  return metrics.map((metric) => metricText(stock, metric)).join(' → ');
}

/** "gross margin 85.0%", "P/E 18.0 → 16.2": a rule's metrics named by the first, in a pick's reason line. */
export function namedMetricsText(stock: ListedStock, metrics: MetricName[]): string {
  if (metrics.length === 0) return '';
  return `${METRIC_WORDS[metrics[0]].nameInASentence} ${metricsText(stock, metrics)}`;
}
