import type { Investor } from '../../types/portfolio';
import type { ListedStock, RecommendationListName } from '../../types/recommendationLists';
import type { NotCheckedHints } from '../companyInfo/RiskSigns';
import { hasSeveralInvestors, investorNameOf } from '../InvestorsContext';

/**
 * The words of the Recommendations page's three lists (RECOMMENDATIONS_FINVIZ_TODO.md, session 3ג). Their rules are the
 * API's, written in Java beside their numbers; only the names and what each list means are written here.
 */

interface ListWords {
  title: string;
  meaning: string;
}

export const LIST_WORDS: Record<RecommendationListName, ListWords> = {
  FAST_GROWTH: { title: 'Fast growth', meaning: 'Sales growing fast at a high margin: the dream list' },
  SLOW_GROWTH: { title: 'Slow growth', meaning: 'Profitable, still growing, not expensive' },
  VALUE: { title: 'Value', meaning: 'Cheap against its earnings, its cash and its book value, still growing' },
};

/** "fast growth": a list's name inside a sentence. */
export function listNameInASentence(list: RecommendationListName): string {
  return LIST_WORDS[list].title.toLowerCase();
}

/** "1st", "2nd", "3rd", "4th", "11th", "22nd". */
export function ordinalText(place: number): string {
  const lastTwoDigits = place % 100;
  if (lastTwoDigits >= 11 && lastTwoDigits <= 13) return `${place}th`;
  switch (place % 10) {
    case 1:
      return `${place}st`;
    case 2:
      return `${place}nd`;
    case 3:
      return `${place}rd`;
    default:
      return `${place}th`;
  }
}

/** "Value", "Slow growth and Value": the other lists, joined as in a sentence. */
export function listNamesText(lists: RecommendationListName[]): string {
  const titles = lists.map((list) => LIST_WORDS[list].title);
  if (titles.length <= 1) return titles.join('');
  return `${titles.slice(0, -1).join(', ')} and ${titles[titles.length - 1]}`;
}

/** "Me · Dana", or "Held" with the account owner alone; '' when nobody holds it. */
export function heldByText(stock: ListedStock, investors: Investor[]): string {
  if (stock.heldByInvestorIds.length === 0) return '';
  if (!hasSeveralInvestors(investors)) return 'Held';
  return stock.heldByInvestorIds.map((investorId) => investorNameOf(investors, investorId)).join(' · ');
}

/** Why a listed stock's company risks are unknown: its four figures come from the screen. */
export const LISTED_STOCK_NOT_CHECKED_HINTS: NotCheckedHints = {
  finnhubDidNotAnswer: 'The screen gave none of the company’s figures, so its risks were never checked.',
  finnhubHadNoFigures: 'The screen gave none of the four figures the risks are checked on.',
};

/** Why a stock has no correlation with the holdings. */
export const NO_CORRELATION_REASON =
  'No figure: the account holds no stocks, or none with 100 trading days in common — or IB hasn’t found the ' +
  'stock’s contract yet.';
