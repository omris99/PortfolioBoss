import { useLocation, useNavigate, useParams } from 'react-router';
import { DrawerShell } from '../components/DrawerShell';
import { EmptyBox } from '../components/EmptyBox';
import { weightsTabsOf } from '../components/graphs/investmentsAndCash';
import { PageHeader } from '../components/PageHeader';
import { RowAnalyzeListedStockButton } from '../components/recommendationLists/AnalyzeListedStock';
import { DownloadCard } from '../components/recommendationLists/DownloadCard';
import { ListCard } from '../components/recommendationLists/ListCard';
import { ListedStockDrawer, listedStockDrawerLabelOf } from '../components/recommendationLists/ListedStockDrawer';
import type { StockInAList } from '../components/recommendationLists/ListedStockSummary';
import { RecommendationsCard } from '../components/recommendationLists/RecommendationsCard';
import { useDocumentTitle } from '../hooks/useDocumentTitle';
import { useListedStockAnalysis } from '../hooks/useListedStockAnalysis';
import { useRecommendationLists } from '../hooks/useRecommendationLists';
import { OPENED_FROM_TABLE, wasOpenedFromTable } from '../lib/drawerAddress';
import { openHoldingsOf } from '../lib/holdings';
import type { PortfolioSnapshot } from '../types/portfolio';
import type { ListedStock, RecommendationListWithItsStocks } from '../types/recommendationLists';

/** Every symbol of the three lists in the page's order, each once — a stock in two lists at its first place: ‹ › follow it. */
function symbolsInPageOrderOf(lists: RecommendationListWithItsStocks[]): string[] {
  const symbols = lists.flatMap((list) => list.stocks.map((stock) => stock.figures.symbol));
  return [...new Set(symbols)];
}

/** The stock of `symbol` as each list it is in has it, in the page's order; empty when no list has it. */
function stockInEachListOf(lists: RecommendationListWithItsStocks[], symbol: string): StockInAList[] {
  return lists.flatMap((list) =>
    list.stocks.filter((stock) => stock.figures.symbol === symbol).map((stock) => ({ list, stock })),
  );
}

/** The symbol `step` away from `symbol` in the page's order, round the ends. */
function neighbourOf(symbols: string[], symbol: string, step: number): string {
  const index = symbols.indexOf(symbol);
  return symbols[(index + step + symbols.length) % symbols.length];
}

function addressOf(symbol: string): string {
  return `/recommendations/${encodeURIComponent(symbol)}`;
}

/**
 * The Recommendations page (/recommendations, RECOMMENDATIONS_FINVIZ_TODO.md session 3ג): where the lists come from,
 * the recommendations of each list, then the three lists from Finviz's screens — fast growth, slow growth and value —,
 * and at /recommendations/BRNK that stock's drawer over them. The open stock lives in the address, by its symbol, so a
 * new download keeps it. Nothing is bought: the paid Analyze reads the web and Claude, one stock at a time. `snapshot`
 * brings the analysis's cost estimate and, for If I buy, the holdings and the cash.
 */
export function RecommendationsPage({ snapshot }: { snapshot: PortfolioSnapshot }) {
  const navigate = useNavigate();
  const location = useLocation();
  const openSymbol = useParams().symbol ?? null;
  const { recommendationLists, errorMessage, isLoading, reload } = useRecommendationLists(snapshot.asOf);
  const { analysisState, runAnalysis } = useListedStockAnalysis(reload);
  const estimate = snapshot.estimatedAnalysisCost;
  const openHoldings = openHoldingsOf(snapshot.holdings);
  const analyze = (stock: ListedStock) => void runAnalysis(stock.figures.symbol, stock.listedStockId);
  const analyzeButtonOf = (stock: ListedStock) => (
    <RowAnalyzeListedStockButton stock={stock} estimate={estimate} analysisState={analysisState} onAnalyze={analyze} />
  );

  const lists = recommendationLists?.lists ?? [];
  const symbolsInPageOrder = symbolsInPageOrderOf(lists);
  const openStockInEachList = openSymbol === null ? [] : stockInEachListOf(lists, openSymbol);
  const isDrawerOpen = openSymbol !== null && openStockInEachList.length > 0;
  useDocumentTitle('Recommendations', isDrawerOpen ? openSymbol : null);

  const openDrawer = (symbol: string) => navigate(addressOf(symbol), { state: OPENED_FROM_TABLE });
  const closeDrawer = () => {
    if (wasOpenedFromTable(location.state)) {
      navigate(-1);
    } else {
      navigate('/recommendations', { replace: true });
    }
  };
  // ‹ › replace the address rather than adding a step per stock to the browser's history.
  const stepTo = (symbol: string) => navigate(addressOf(symbol), { replace: true, state: location.state });

  return (
    <>
      <PageHeader
        title="Recommendations"
        description="US stocks to hold for 2–5 years, from three Finviz screens. Momentum and company risks are shown beside each stock; they don’t change the pick."
      />
      {recommendationLists === null ? (
        <EmptyBox message={isLoading ? 'Loading the lists…' : (errorMessage ?? 'No data.')} />
      ) : (
        <div className="flex flex-col gap-5">
          <DownloadCard recommendationLists={recommendationLists} />
          {lists.length > 0 && (
            <>
              <RecommendationsCard recommendationLists={recommendationLists} onOpen={openDrawer} />
              {lists.map((list) => (
                <ListCard
                  key={list.recommendationList}
                  list={list}
                  openSymbol={isDrawerOpen ? openSymbol : null}
                  onOpen={openDrawer}
                  analyzeButtonOf={analyzeButtonOf}
                />
              ))}
            </>
          )}
        </div>
      )}
      {/* One shell while a drawer is open, a new drawer in it per stock: ‹ › fade the next one in. */}
      {isDrawerOpen && (
        <DrawerShell ariaLabel={listedStockDrawerLabelOf(openStockInEachList)} onClose={closeDrawer}>
          <ListedStockDrawer
            key={openSymbol}
            stockInEachList={openStockInEachList}
            navigation={{
              previousLabel: neighbourOf(symbolsInPageOrder, openSymbol, -1),
              nextLabel: neighbourOf(symbolsInPageOrder, openSymbol, 1),
              onPrevious: () => stepTo(neighbourOf(symbolsInPageOrder, openSymbol, -1)),
              onNext: () => stepTo(neighbourOf(symbolsInPageOrder, openSymbol, 1)),
            }}
            estimate={estimate}
            analysisState={analysisState}
            onAnalyze={analyze}
            weightsTabs={weightsTabsOf(openHoldings, snapshot.totalCashValue, snapshot.investors)}
            openHoldings={openHoldings}
          />
        </DrawerShell>
      )}
    </>
  );
}
