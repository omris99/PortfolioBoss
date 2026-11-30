import { useState } from 'react';
import { analyzeListedStock, errorMessageOf } from '../lib/apiClient';
import type { AnalysisRun } from '../types/portfolio';

/**
 * Where the page's paid analysis stands: one stock at a time, by its symbol — the stock's button in its row and in its
 * drawer read the same state and agree, and every other button waits while one runs.
 */
export type ListedStockAnalysisState =
  | { kind: 'idle' }
  | { kind: 'running'; symbol: string }
  | { kind: 'done'; symbol: string; run: AnalysisRun }
  | { kind: 'failed'; symbol: string; message: string };

export function isListedStockAnalysisRunning(analysisState: ListedStockAnalysisState): boolean {
  return analysisState.kind === 'running';
}

/** What `RunOutcome` shows for one stock's run: running, what it did and cost, or the API's reason it refused. */
export function listedStockRunOutcomeOf(analysisState: ListedStockAnalysisState, symbol: string) {
  if (analysisState.kind === 'idle' || analysisState.symbol !== symbol) {
    return { isRunning: false, lastRun: null, errorMessage: null };
  }
  return {
    isRunning: analysisState.kind === 'running',
    lastRun: analysisState.kind === 'done' ? analysisState.run : null,
    errorMessage: analysisState.kind === 'failed' ? analysisState.message : null,
  };
}

/** Why the stock's own last run failed — refused, or answered with the stock among its failures —; `null` otherwise. */
export function listedStockFailureOf(analysisState: ListedStockAnalysisState, symbol: string): string | null {
  if (analysisState.kind === 'idle' || analysisState.symbol !== symbol) return null;
  if (analysisState.kind === 'failed') return analysisState.message;
  if (analysisState.kind !== 'done') return null;
  const failure = analysisState.run.failed.find((failedStock) => failedStock.symbol === symbol);
  return failure === undefined ? null : failure.message;
}

/**
 * Runs one stock's paid analysis, then `onAnalyzed` (the lists' reload), so "done" shows only once the new analysis is
 * on the page. A refusal keeps the server's words ("…TAVILY_API_KEY is not set…").
 */
export function useListedStockAnalysis(onAnalyzed: () => Promise<void>) {
  const [analysisState, setAnalysisState] = useState<ListedStockAnalysisState>({ kind: 'idle' });

  const runAnalysis = async (symbol: string, listedStockId: number) => {
    setAnalysisState({ kind: 'running', symbol });
    try {
      const run = await analyzeListedStock(listedStockId);
      await onAnalyzed();
      setAnalysisState({ kind: 'done', symbol, run });
    } catch (error) {
      setAnalysisState({ kind: 'failed', symbol, message: errorMessageOf(error) });
    }
  };

  return { analysisState, runAnalysis };
}
