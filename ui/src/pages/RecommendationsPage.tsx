import { useState } from 'react';
import { useLocation, useNavigate, useParams } from 'react-router';
import { DrawerShell } from '../components/DrawerShell';
import { EmptyBox } from '../components/EmptyBox';
import { FormError } from '../components/FormFields';
import { weightsTabsOf } from '../components/graphs/investmentsAndCash';
import { ConfirmDialog } from '../components/Modal';
import { PageHeader } from '../components/PageHeader';
import { RowAnalyzeListedStockButton } from '../components/recommendationLists/AnalyzeListedStock';
import { DownloadCard } from '../components/recommendationLists/DownloadCard';
import { FollowingCard } from '../components/recommendationLists/FollowingCard';
import { FollowStar } from '../components/recommendationLists/FollowStar';
import { ListCard } from '../components/recommendationLists/ListCard';
import { ListedStockDrawer, listedStockDrawerLabelOf } from '../components/recommendationLists/ListedStockDrawer';
import { stockInEachListOf } from '../components/recommendationLists/ListedStockSummary';
import { RecommendationsCard } from '../components/recommendationLists/RecommendationsCard';
import { useDocumentTitle } from '../hooks/useDocumentTitle';
import { useFollowing } from '../hooks/useFollowing';
import { useListedStockAnalysis } from '../hooks/useListedStockAnalysis';
import { useRecommendationLists } from '../hooks/useRecommendationLists';
import { OPENED_FROM_TABLE, wasOpenedFromTable } from '../lib/drawerAddress';
import { formatDayOf, formatMoney } from '../lib/format';
import { openHoldingsOf } from '../lib/holdings';
import type { PortfolioSnapshot } from '../types/portfolio';
import type { FollowedStock, ListedStock, RecommendationListWithItsStocks } from '../types/recommendationLists';

/**
 * Every symbol of the page in its order, each once — the followed stocks first, as their card comes before the lists,
 * then the three lists'; a stock in two places at its first: ‹ › follow it.
 */
function symbolsInPageOrderOf(followedStocks: FollowedStock[], lists: RecommendationListWithItsStocks[]): string[] {
  const symbols = [
    ...followedStocks.map((followedStock) => followedStock.symbol),
    ...lists.flatMap((list) => list.stocks.map((stock) => stock.figures.symbol)),
  ];
  return [...new Set(symbols)];
}

/** The symbol `step` away from `symbol` in the page's order, round the ends. */
function neighbourOf(symbols: string[], symbol: string, step: number): string {
  const index = symbols.indexOf(symbol);
  return symbols[(index + step + symbols.length) % symbols.length];
}

function addressOf(symbol: string): string {
  return `/recommendations/${encodeURIComponent(symbol)}`;
}

/** "DDOG · starred 30/11/2026 at 170.86": what the confirm forgets. */
function starredItemText(followedStock: FollowedStock): string {
  const priceText = followedStock.priceAtTheStar === null ? '' : ` at ${formatMoney(followedStock.priceAtTheStar)}`;
  return `${followedStock.symbol} · starred ${formatDayOf(new Date(followedStock.followedAt))}${priceText}`;
}

/**
 * The Recommendations page (/recommendations, RECOMMENDATIONS_FINVIZ_TODO.md session 3ג): where the lists come from,
 * the recommendations of each list, the followed stocks (session 5), then the three lists from Finviz's screens — fast
 * growth, slow growth and value —, and at /recommendations/BRNK that stock's drawer over them, a followed stock's too
 * once it left the lists. The open stock lives in the address, by its symbol, so a new download keeps it. Nothing is
 * bought: the paid Analyze reads the web and Claude, one stock at a time, and a star only follows a stock. `snapshot`
 * brings the analysis's cost estimate and, for If I buy, the holdings and the cash.
 */
export function RecommendationsPage({ snapshot }: { snapshot: PortfolioSnapshot }) {
  const navigate = useNavigate();
  const location = useLocation();
  const openSymbol = useParams().symbol ?? null;
  const { recommendationLists, errorMessage, isLoading, reload } = useRecommendationLists(snapshot.asOf);
  const { analysisState, runAnalysis } = useListedStockAnalysis(reload);
  const { symbolBeingFollowed, followErrorMessage, follow, stopFollowing } = useFollowing(reload);
  const [stockToStopFollowing, setStockToStopFollowing] = useState<FollowedStock | null>(null);
  const estimate = snapshot.estimatedAnalysisCost;
  const openHoldings = openHoldingsOf(snapshot.holdings);
  const analyze = (stock: ListedStock) => void runAnalysis(stock.figures.symbol, stock.listedStockId);
  const analyzeButtonOf = (stock: ListedStock) => (
    <RowAnalyzeListedStockButton stock={stock} estimate={estimate} analysisState={analysisState} onAnalyze={analyze} />
  );

  const lists = recommendationLists?.lists ?? [];
  const followedStocks = recommendationLists?.followedStocks ?? [];
  const followedStockOf = (symbol: string) =>
    followedStocks.find((followedStock) => followedStock.symbol === symbol) ?? null;
  /** Empty, a press follows the stock; full, it asks before it stops following it. */
  const starOf = (stock: ListedStock) => {
    const symbol = stock.figures.symbol;
    const followedStock = followedStockOf(symbol);
    return (
      <FollowStar
        symbol={symbol}
        isFollowed={followedStock !== null}
        isBeingFollowed={symbolBeingFollowed === symbol}
        onPress={() => (followedStock === null ? void follow(stock) : setStockToStopFollowing(followedStock))}
      />
    );
  };

  const symbolsInPageOrder = symbolsInPageOrderOf(followedStocks, lists);
  const openStockInEachList = openSymbol === null ? [] : stockInEachListOf(lists, openSymbol);
  const openFollowedStock = openSymbol === null ? null : followedStockOf(openSymbol);
  const openStock = openStockInEachList[0]?.stock ?? openFollowedStock?.stock ?? null;
  const isDrawerOpen = openSymbol !== null && openStock !== null;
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
          {followErrorMessage !== null && <FormError>{followErrorMessage}</FormError>}
          {lists.length > 0 && (
            <>
              <RecommendationsCard recommendationLists={recommendationLists} starOf={starOf} onOpen={openDrawer} />
              <FollowingCard
                followedStocks={followedStocks}
                lists={lists}
                starOf={(followedStock) => starOf(followedStock.stock)}
                onOpen={openDrawer}
              />
              {lists.map((list) => (
                <ListCard
                  key={list.recommendationList}
                  list={list}
                  openSymbol={isDrawerOpen ? openSymbol : null}
                  onOpen={openDrawer}
                  starOf={starOf}
                  analyzeButtonOf={analyzeButtonOf}
                />
              ))}
            </>
          )}
        </div>
      )}
      {/* One shell while a drawer is open, a new drawer in it per stock: ‹ › fade the next one in. */}
      {isDrawerOpen && (
        <DrawerShell ariaLabel={listedStockDrawerLabelOf(openSymbol, openStockInEachList)} onClose={closeDrawer}>
          <ListedStockDrawer
            key={openSymbol}
            stock={openStock}
            stockInEachList={openStockInEachList}
            followedStock={openFollowedStock}
            star={starOf(openStock)}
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
      {stockToStopFollowing !== null && (
        <ConfirmDialog
          title={`Stop following ${stockToStopFollowing.symbol}?`}
          item={starredItemText(stockToStopFollowing)}
          confirmLabel="Stop following"
          confirmingLabel="Stopping…"
          onConfirm={() => stopFollowing(stockToStopFollowing)}
          onClose={() => setStockToStopFollowing(null)}
        >
          The star’s date and price will be forgotten.
        </ConfirmDialog>
      )}
    </>
  );
}
