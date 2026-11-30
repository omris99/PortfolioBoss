import { defaultCommissionFor } from '../../lib/orderCommission';
import type { Holding } from '../../types/portfolio';
import { investmentIn, type InvestmentsAndCash } from '../graphs/investmentsAndCash';
import { portfolioWeightsOf, wholeAccountOf } from '../graphs/portfolioWeights';
import { calculateWholeSharesForAmount, type CannotCalculate } from './targetWeight';

/**
 * "If I buy" (DESIGN_BRIEF.md §8.3), the arithmetic: what buying a scanned stock for an amount comes to on one tab —
 * whole shares at its last close, the default commission, and the stock's and its sector's weights after. As in the
 * Weight tab's purchase, cash turns into shares, so the whole account keeps its size, and the commission is too small to
 * change the weights, which leave it out.
 */

/**
 * The stock If I buy works out a purchase of — a stock of the Recommendations lists (session 3ג) —, as much of it as
 * the calculation needs.
 */
export interface StockToBuy {
  symbol: string;
  /** Its IB contract, to find it among the holdings; `null` while IB hasn't found it — then it isn't held. */
  conId: number | null;
  /** What a share is bought at here. */
  price: number;
  /** The line under the result says what the price is: "the last close of 28/11/2026". */
  priceWords: string;
  /** Its source's words for its sector, the broad one first: matched against the holdings' sectors. */
  sectorWords: (string | null)[];
  /** Whose words they are: "Finviz". */
  sectorSource: string;
}

/** The sector the user picked for the stock: one of their own, or one none of their holdings has yet. */
export type SectorChoice = { kind: 'sector'; name: string } | { kind: 'notHeldYet' };

export interface SectorAfter {
  /** Of the money in stocks, 0–100. */
  percentBefore: number;
  percentAfter: number;
}

export interface Purchase {
  shareCount: number;
  /** The shares at the price, before the commission. */
  cost: number;
  commission: number;
  /** The shares of it the tab already holds — the investor's, on their tab. */
  heldQuantity: number;
  /** The stock after, with the shares already held, of the whole account — on an investor's tab, of all their money. */
  stockPercentAfter: number;
  /** `null` while no sector is picked. */
  sectorAfter: SectorAfter | null;
  cash: number;
  /** The cash pays for the shares and the commission. */
  isCoveredByCash: boolean;
}

/**
 * The most an amount field takes (2026-11-25, his rule): 7 digits of dollars — up to 9,999,999 — and 2 of cents. A longer
 * amount made the Averaging calculator's figures after the purchase run past their columns; the field refuses the key
 * that would pass it, rather than explaining afterwards.
 */
export const AMOUNT_WHOLE_DIGITS_LIMIT = 7;
export const AMOUNT_CENTS_DIGITS_LIMIT = 2;

function countDigits(text: string): number {
  return (text.match(/\d/g) ?? []).length;
}

/**
 * Whether a text typed in an amount field keeps to the limits above; the commas are not counted. Anything else that
 * isn't an amount — a letter, a second point — passes, for `amountOf` to say why it can't be used.
 */
export function isAmountWithinDigitLimit(typedText: string): boolean {
  const [dollars, cents = ''] = typedText.replace(/,/g, '').split('.');
  return countDigits(dollars) <= AMOUNT_WHOLE_DIGITS_LIMIT && countDigits(cents) <= AMOUNT_CENTS_DIGITS_LIMIT;
}

/** The amount typed in, in dollars; or why it can't be used. Empty is neither: nothing is calculated yet. */
export function amountOf(typedText: string): number | CannotCalculate | null {
  const withoutCommas = typedText.replace(/,/g, '').trim();
  if (withoutCommas === '') return null;
  const amount = Number(withoutCommas);
  if (!Number.isFinite(amount) || amount <= 0) return { reason: 'Type an amount in USD, like 5000.' };
  return amount;
}

/** The sector's part of the money in stocks before and after `cost` more of it is bought. */
function sectorAfterOf(
  tab: InvestmentsAndCash,
  sectorChoice: SectorChoice,
  stocksValue: number,
  cost: number,
): SectorAfter {
  const sectorWeight =
    sectorChoice.kind === 'sector'
      ? portfolioWeightsOf(tab).bySector.find((weight) => weight.sector === sectorChoice.name)
      : undefined;
  const sectorValue = sectorWeight?.marketValue ?? 0;
  return {
    percentBefore: stocksValue > 0 ? (sectorValue / stocksValue) * 100 : 0,
    percentAfter: ((sectorValue + cost) / (stocksValue + cost)) * 100,
  };
}

/**
 * What buying `amount` of the stock at `price` comes to on `tab`, or why it can't be worked out. `heldAs`: the stock as
 * an open holding, when the account holds it already — its shares on the tab count in its weight after.
 */
export function purchaseOf(
  tab: InvestmentsAndCash,
  price: number,
  amount: number,
  heldAs: Holding | null,
  sectorChoice: SectorChoice | null,
): Purchase | CannotCalculate {
  const wholeAccount = wholeAccountOf(tab);
  if (wholeAccount === null) {
    const reason = `No weight can be worked out: ${tab.wholeName} is unknown (IB reported no cash) or not above zero.`;
    return { reason };
  }
  const shareCount = calculateWholeSharesForAmount(amount, price);
  if (typeof shareCount !== 'number') return shareCount;

  const held = heldAs === null ? null : investmentIn(tab, heldAs);
  const heldValue = held?.marketValue ?? 0;
  const cost = shareCount * price;
  const commission = defaultCommissionFor(shareCount);
  const stocksValue = wholeAccount.value - wholeAccount.cash;
  return {
    shareCount,
    cost,
    commission,
    heldQuantity: held?.quantity ?? 0,
    stockPercentAfter: ((heldValue + cost) / wholeAccount.value) * 100,
    sectorAfter: sectorChoice === null ? null : sectorAfterOf(tab, sectorChoice, stocksValue, cost),
    cash: wholeAccount.cash,
    isCoveredByCash: cost + commission <= wholeAccount.cash,
  };
}

/** IB's sectors of the open holdings, A to Z: the list a scanned stock's sector is picked from. */
export function sectorsOfHoldings(openHoldings: Holding[]): string[] {
  const sectors = openHoldings.map((holding) => holding.sector).filter((sector) => sector !== null);
  return [...new Set(sectors)].sort((first, second) => first.localeCompare(second));
}

/** The user's sector named like one of the source's words for the stock ("Technology", "Software"), ignoring case. */
export function matchingSectorOf(sectorWords: (string | null)[], sectors: string[]): string | null {
  const sectorWordsInLowerCase = sectorWords.filter((word) => word !== null).map((word) => word.toLowerCase());
  return sectors.find((sector) => sectorWordsInLowerCase.includes(sector.toLowerCase())) ?? null;
}
