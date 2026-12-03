import { useState, type ReactNode } from 'react';
import type { ListedStockAnalysisState } from '../../hooks/useListedStockAnalysis';
import { EMPTY_VALUE, formatDate, formatMoney, formatSignedPercentOneDecimal } from '../../lib/format';
import { TAG_CLASS } from '../../lib/styles';
import type { EstimatedAnalysisCost, Holding } from '../../types/portfolio';
import type { FollowedStock, ListedStock } from '../../types/recommendationLists';
import { AnalysisPanel, SubHeading } from '../AnalysisPanel';
import { CompanyPanel } from '../companyInfo/CompanyPanel';
import { RiskSignsLine } from '../companyInfo/RiskSigns';
import {
  DrawerFrame,
  KeyFigure,
  KeyFigureExtra,
  KeyFigures,
  type DrawerNavigation,
  type DrawerTab,
} from '../DrawerFrame';
import type { InvestmentsAndCash } from '../graphs/investmentsAndCash';
import { useInvestors } from '../InvestorsContext';
import { MomentumMark, MomentumPanel } from '../Momentum';
import type { StockToBuy } from '../weightCalculator/ifIBuy';
import { IfIBuyPanel } from '../weightCalculator/IfIBuyPanel';
import { DrawerAnalyzeListedStockButton } from './AnalyzeListedStock';
import { FinvizTargetSection } from './FinvizTargetSection';
import { heldByText, LIST_WORDS, listNamesText, LISTED_STOCK_NOT_CHECKED_HINTS } from './listTexts';
import { ListedStockSummary, type StockInAList } from './ListedStockSummary';
import { metricText } from './metricTexts';
import { NewsEvents } from './NewsEvents';

type ListedStockTab = 'summary' | 'momentum' | 'analysis' | 'company' | 'ifIBuy';

const TABS: DrawerTab<ListedStockTab>[] = [
  { key: 'summary', label: 'Summary' },
  { key: 'momentum', label: 'Momentum' },
  { key: 'analysis', label: 'Analysts & news' },
  { key: 'company', label: 'Company' },
  { key: 'ifIBuy', label: 'If I buy' },
];

const NOT_ANALYZED_TEXT =
  'Not analyzed yet. Analyze searches the web for its analyst ratings and news, and Claude reads what it finds. It ' +
  'doesn’t change the recommendation.';

/** A list's tag in the header: on the pale yellow, with its place, where the stock is recommended. */
export function ListTag({ stockInAList }: { stockInAList: StockInAList }) {
  const title = LIST_WORDS[stockInAList.list.recommendationList].title;
  const place = stockInAList.stock.placeAmongTheRecommendations;
  if (place === null) return <span className={TAG_CLASS}>{title}</span>;
  return (
    <span className="inline-flex h-[18px] items-center whitespace-nowrap rounded-sm bg-recommended px-1.5 text-caption font-medium text-ink">
      {title}: recommended #{place}
    </span>
  );
}

/** IB's last close once its closes are read — the screen's price before. */
function priceOf(stock: ListedStock): number | null {
  return stock.momentum?.lastClose ?? stock.figures.price;
}

/** A followed stock the latest download has in no list (session 5): in place of a list's tag. */
export function NoLongerInTheListsTag() {
  return <span className={TAG_CLASS}>No longer in the lists</span>;
}

/** The tags beside the symbol: each list's, or that it left them, and who holds it. */
export function ListedStockTags({ stock, stockInEachList }: { stock: ListedStock; stockInEachList: StockInAList[] }) {
  const heldBy = heldByText(stock, useInvestors());
  return (
    <>
      {stockInEachList.length === 0 && <NoLongerInTheListsTag />}
      {stockInEachList.map((stockInAList) => (
        <ListTag key={stockInAList.list.recommendationList} stockInAList={stockInAList} />
      ))}
      {heldBy !== '' && <span className={TAG_CLASS}>In the portfolio: {heldBy}</span>}
    </>
  );
}

/** The five figures under the title: the price, the analysts' target, the market cap, the momentum, the year. */
export function ListedStockKeyFigures({ stock }: { stock: ListedStock }) {
  const momentum = stock.momentum;
  return (
    <KeyFigures>
      <KeyFigure
        label="Last close"
        value={formatMoney(priceOf(stock))}
        extra={
          <KeyFigureExtra>{momentum === null ? 'the screen’s price' : `close of ${formatDate(momentum.asOf)}`}</KeyFigureExtra>
        }
      />
      <KeyFigure
        label="Analysts’ target"
        value={formatSignedPercentOneDecimal(stock.upsideToTheAnalystsTargetPercent)}
        extra={
          <KeyFigureExtra>
            {stock.figures.analystTargetPrice === null
              ? 'none from Finviz'
              : `${formatMoney(stock.figures.analystTargetPrice)} · Finviz`}
          </KeyFigureExtra>
        }
      />
      <KeyFigure
        label="Market cap"
        value={metricText(stock, 'marketCapMillions')}
        extra={<KeyFigureExtra>from the screen</KeyFigureExtra>}
      />
      <KeyFigure
        label="Momentum"
        value={<MomentumMark momentum={momentum} showScore />}
        extra={<KeyFigureExtra>IB’s daily closes</KeyFigureExtra>}
      />
      <KeyFigure
        label="Year"
        value={momentum === null ? EMPTY_VALUE : formatSignedPercentOneDecimal(momentum.yearReturnPercent)}
        extra={
          momentum !== null && (
            <KeyFigureExtra>{momentum.monthsInMarket === 1 ? '1 month' : `${momentum.monthsInMarket} months`}</KeyFigureExtra>
          )
        }
      />
    </KeyFigures>
  );
}

/** The latest report the screen showed, when it is past: Finviz shows it until the next one is announced. */
function LatestReportNote({ stock }: { stock: ListedStock }) {
  const latestOrNext = stock.figures.latestOrNextEarningsDate;
  if (stock.companyInfo.nextEarningsDate !== null || latestOrNext === null) return null;
  return (
    <p className="mt-2 text-caption text-faint">
      The latest report was on {formatDate(latestOrNext.date)}: Finviz shows it until the next one is announced.
    </p>
  );
}

/** The Company tab: the screen's four figures, then what they are for here. */
function ListedStockCompanyPanel({ stock }: { stock: ListedStock }) {
  return (
    <CompanyPanel companyInfo={stock.companyInfo} notCheckedHints={LISTED_STOCK_NOT_CHECKED_HINTS}>
      <LatestReportNote stock={stock} />
      <SubHeading>For the recommendation</SubHeading>
      <p>
        The company risks are shown, not counted. A stock is recommended by its list’s own rule and the analysts’
        target, as Summary shows them.
      </p>
    </CompanyPanel>
  );
}

/** What If I buy needs of the stock: its price, its contract and Finviz's words for its sector. */
function stockToBuyOf(stock: ListedStock): StockToBuy | null {
  const price = priceOf(stock);
  if (price === null) return null;
  return {
    symbol: stock.figures.symbol,
    conId: stock.conId,
    price,
    priceWords:
      stock.momentum === null ? 'the screen’s price' : `the last close of ${formatDate(stock.momentum.asOf)}`,
    sectorWords: [stock.figures.sector, stock.figures.industry],
    sectorSource: 'Finviz',
  };
}

/**
 * The drawer's name, what a screen reader announces when it opens: "BRNK, Slow growth and Value"; "STRX, no longer in
 * the lists" for a followed stock that left them.
 */
export function listedStockDrawerLabelOf(symbol: string, stockInEachList: StockInAList[]): string {
  if (stockInEachList.length === 0) return `${symbol}, no longer in the lists`;
  return `${symbol}, ${listNamesText(stockInEachList.map(({ list }) => list.recommendationList))}`;
}

/**
 * A listed stock's drawer (/recommendations/:symbol, session 3ג, the drawing of 30.11.2026) — the frame of a holding's.
 * One drawer for a stock, whatever number of lists it is in: `stockInEachList` holds it as each list has it, in the
 * page's order — empty for a followed stock that left the lists (session 5), whose `stock` is built from its own
 * figures. ‹ › step through the page's stocks; its Analyze runs through the page, so the row's and this one agree.
 *
 * @param followedStock the stock's star, when it is followed: Summary says since when
 * @param star          the star before the symbol
 */
export function ListedStockDrawer({
  stock,
  stockInEachList,
  followedStock,
  star,
  navigation,
  estimate,
  analysisState,
  onAnalyze,
  weightsTabs,
  openHoldings,
}: {
  stock: ListedStock;
  stockInEachList: StockInAList[];
  followedStock: FollowedStock | null;
  star: ReactNode;
  navigation: DrawerNavigation;
  estimate: EstimatedAnalysisCost | null;
  analysisState: ListedStockAnalysisState;
  onAnalyze: (stock: ListedStock) => void;
  weightsTabs: InvestmentsAndCash[];
  openHoldings: Holding[];
}) {
  const [activeTab, setActiveTab] = useState<ListedStockTab>('summary');
  const stockToBuy = stockToBuyOf(stock);
  const sublineParts = [stock.figures.companyName, stock.figures.sector, stock.figures.industry].filter(
    (part) => part !== null,
  );

  const renderTab = () => {
    switch (activeTab) {
      case 'summary':
        return <ListedStockSummary stock={stock} stockInEachList={stockInEachList} followedStock={followedStock} />;
      case 'momentum':
        return <MomentumPanel momentum={stock.momentum} />;
      case 'analysis':
        return (
          <>
            <FinvizTargetSection stock={stock} />
            <AnalysisPanel
              analysis={stock.analysis}
              analyzeButton={
                <DrawerAnalyzeListedStockButton
                  stock={stock}
                  estimate={estimate}
                  analysisState={analysisState}
                  onAnalyze={onAnalyze}
                />
              }
              notAnalyzedText={NOT_ANALYZED_TEXT}
            >
              {stock.analysis !== null && <NewsEvents events={stock.analysis.newsEvents} />}
            </AnalysisPanel>
          </>
        );
      case 'company':
        return <ListedStockCompanyPanel stock={stock} />;
      case 'ifIBuy':
        return stockToBuy === null ? (
          <p className="py-6 text-muted">No price for it yet: neither IB’s closes nor the screen’s price.</p>
        ) : (
          <IfIBuyPanel stock={stockToBuy} tabs={weightsTabs} openHoldings={openHoldings} />
        );
    }
  };
  return (
    <DrawerFrame
      dot={star}
      title={stock.figures.symbol}
      tags={<ListedStockTags stock={stock} stockInEachList={stockInEachList} />}
      subline={sublineParts.length === 0 ? EMPTY_VALUE : sublineParts.join(' · ')}
      figures={<ListedStockKeyFigures stock={stock} />}
      warning={
        <RiskSignsLine
          companyInfo={stock.companyInfo}
          yearReturnPercent={stock.momentum?.yearReturnPercent ?? null}
          notCheckedHints={LISTED_STOCK_NOT_CHECKED_HINTS}
        />
      }
      tabs={TABS}
      activeTab={activeTab}
      onTabChange={setActiveTab}
      navigation={navigation}
    >
      {renderTab()}
    </DrawerFrame>
  );
}
