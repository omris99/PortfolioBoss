import { useCallback, useEffect, useState } from 'react';
import type { RecommendationLists } from '../types/recommendationLists';

const API_UNREACHABLE_MESSAGE = 'Could not reach the PortfolioBoss API. Is ./run.sh running?';

/**
 * Loads the Recommendations lists on mount, and again whenever `portfolioSyncedAt` — the portfolio's `asOf` — changes: a
 * sync may have downloaded new lists, and it changes their closes and the holdings they are compared with. `reload`
 * loads them again, after an analysis. Before the first download the API answers with no list — not an error. The
 * previous lists stay in place while reloading.
 */
export function useRecommendationLists(portfolioSyncedAt: string) {
  const [recommendationLists, setRecommendationLists] = useState<RecommendationLists | null>(null);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [isLoading, setIsLoading] = useState(true);

  const loadRecommendationLists = useCallback(async () => {
    setIsLoading(true);
    try {
      const response = await fetch('/api/recommendation-lists');
      if (!response.ok) throw new Error(`The API answered HTTP ${response.status}`);
      setRecommendationLists((await response.json()) as RecommendationLists);
      setErrorMessage(null);
    } catch {
      setErrorMessage(API_UNREACHABLE_MESSAGE);
    } finally {
      setIsLoading(false);
    }
  }, []);

  // `portfolioSyncedAt` is not read inside: it is listed so that a new sync runs the load again.
  useEffect(() => {
    void loadRecommendationLists();
  }, [loadRecommendationLists, portfolioSyncedAt]);

  return { recommendationLists, errorMessage, isLoading, reload: loadRecommendationLists };
}
