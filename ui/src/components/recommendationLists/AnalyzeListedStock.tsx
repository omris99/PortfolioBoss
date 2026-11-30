import type { KeyboardEvent, MouseEvent } from 'react';
import { LoaderCircle, ScanSearch, TriangleAlert } from 'lucide-react';
import {
  isListedStockAnalysisRunning,
  listedStockFailureOf,
  listedStockRunOutcomeOf,
  type ListedStockAnalysisState,
} from '../../hooks/useListedStockAnalysis';
import { SMALL_SECONDARY_BUTTON_CLASS } from '../../lib/styles';
import type { EstimatedAnalysisCost } from '../../types/portfolio';
import type { ListedStock } from '../../types/recommendationLists';
import { ConfirmBeforeRun, CostSentence, estimatedCostText, RunningIcon, RunOutcome } from '../AnalyzeControls';
import { Hint } from '../Hint';

/**
 * A listed stock's paid analysis (session 3א2): in its row, after a confirm, and in its drawer, at once. One run at a
 * time on the page: while one runs, every other button waits. The analysis counts for nothing in the recommendation.
 */

const ANOTHER_RUN_HINT = 'Another analysis is running: wait for it to finish.';

/** What one stock's Analyze does and costs, on hover. */
function analyzeHintOf(symbol: string, estimate: EstimatedAnalysisCost | null): string {
  const costText = estimatedCostText(estimate, 1);
  const cost = costText === null ? '. What it costs shows once a stock has been analyzed' : `: ${costText}`;
  return (
    `Search the web for ${symbol}’s analyst ratings and news, and have Claude read them${cost}. ` +
    'It doesn’t change the recommendation.'
  );
}

/** A click or a key on the row's button — or in its confirm, which React counts as inside it — is not the row's. */
function keepFromTheRow(event: MouseEvent | KeyboardEvent) {
  event.stopPropagation();
}

/** The row's button's hint: what it does and costs — or that it runs, waits for another run, or failed and why. */
function rowHintOf(
  stock: ListedStock,
  estimate: EstimatedAnalysisCost | null,
  analysisState: ListedStockAnalysisState,
  failure: string | null,
): string {
  const symbol = stock.figures.symbol;
  if (listedStockRunOutcomeOf(analysisState, symbol).isRunning) return `Analyzing ${symbol}…`;
  if (isListedStockAnalysisRunning(analysisState)) return ANOTHER_RUN_HINT;
  if (failure !== null) return `The last analysis of ${symbol} failed: ${failure}`;
  return analyzeHintOf(symbol, estimate);
}

/** The row's icon while its own run runs or failed: the spinner, or the triangle with the reason in its hint. */
function RowAnalyzeIcon({ isRunning, failure }: { isRunning: boolean; failure: string | null }) {
  if (isRunning) return <LoaderCircle size={16} className="turning-icon text-accent" aria-hidden="true" />;
  if (failure !== null) return <TriangleAlert size={16} className="text-negative" aria-hidden="true" />;
  return <ScanSearch size={16} aria-hidden="true" />;
}

/**
 * A row's Analyze (the lists' last column): a small icon button whose hint gives the estimate; a click asks first,
 * toward the left. Its clicks never open the row.
 */
export function RowAnalyzeListedStockButton({
  stock,
  estimate,
  analysisState,
  onAnalyze,
}: {
  stock: ListedStock;
  estimate: EstimatedAnalysisCost | null;
  analysisState: ListedStockAnalysisState;
  onAnalyze: (stock: ListedStock) => void;
}) {
  const symbol = stock.figures.symbol;
  const isRunning = listedStockRunOutcomeOf(analysisState, symbol).isRunning;
  const failure = listedStockFailureOf(analysisState, symbol);
  return (
    <span onClick={keepFromTheRow} onKeyDown={keepFromTheRow} className="inline-flex">
      <ConfirmBeforeRun
        trigger={
          <button
            type="button"
            aria-label={`Analyze ${symbol}`}
            disabled={isListedStockAnalysisRunning(analysisState)}
            className="inline-flex h-7 w-7 items-center justify-center rounded-md text-muted hover:bg-accent-soft hover:text-accent disabled:cursor-default disabled:hover:bg-transparent disabled:hover:text-muted"
          >
            <RowAnalyzeIcon isRunning={isRunning} failure={failure} />
          </button>
        }
        triggerHint={rowHintOf(stock, estimate, analysisState, failure)}
        confirmLabel={`Analyze ${symbol}`}
        onConfirm={() => onAnalyze(stock)}
        align="end"
      >
        <p className="text-body font-semibold">Analyze {symbol}?</p>
        <p className="mt-1 text-muted">
          <CostSentence estimate={estimate} stockCount={1} />
          Its analyst ratings and news, read by Claude. It doesn’t change the recommendation.
        </p>
      </ConfirmBeforeRun>
    </span>
  );
}

/** "Analyze VELQ" in the stock's drawer: one stock, about five cents, so it runs at once, as a holding's does. */
export function DrawerAnalyzeListedStockButton({
  stock,
  estimate,
  analysisState,
  onAnalyze,
}: {
  stock: ListedStock;
  estimate: EstimatedAnalysisCost | null;
  analysisState: ListedStockAnalysisState;
  onAnalyze: (stock: ListedStock) => void;
}) {
  const symbol = stock.figures.symbol;
  const outcome = listedStockRunOutcomeOf(analysisState, symbol);
  const isOtherRunRunning = isListedStockAnalysisRunning(analysisState) && !outcome.isRunning;
  return (
    <span className="inline-flex flex-wrap items-center gap-2">
      <RunOutcome
        isRunning={outcome.isRunning}
        runningText={null}
        lastRun={outcome.lastRun}
        errorMessage={outcome.errorMessage}
      />
      <Hint text={isOtherRunRunning ? ANOTHER_RUN_HINT : analyzeHintOf(symbol, estimate)} align="end" focusable={false}>
        <button
          type="button"
          onClick={() => onAnalyze(stock)}
          disabled={isListedStockAnalysisRunning(analysisState)}
          className={SMALL_SECONDARY_BUTTON_CLASS}
        >
          <RunningIcon isRunning={outcome.isRunning} size={14} />
          {outcome.isRunning ? 'Analyzing…' : `Analyze ${symbol}`}
        </button>
      </Hint>
    </span>
  );
}
