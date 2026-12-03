import { useState } from 'react';
import { errorMessageOf, followStock, stopFollowingStock } from '../lib/apiClient';
import type { FollowedStock, ListedStock } from '../types/recommendationLists';

/**
 * The star on the Recommendations page (session 5): following a stock, then `onChanged` (the lists' reload), so the star
 * fills only once the stock is in Following. Stopping is asked first, in a confirm that shows its own refusal, so it only
 * calls the API and reloads. A refused follow keeps the server's words.
 */
export function useFollowing(onChanged: () => Promise<void>) {
  const [symbolBeingFollowed, setSymbolBeingFollowed] = useState<string | null>(null);
  const [followErrorMessage, setFollowErrorMessage] = useState<string | null>(null);

  const follow = async (stock: ListedStock) => {
    setSymbolBeingFollowed(stock.figures.symbol);
    setFollowErrorMessage(null);
    try {
      await followStock(stock.listedStockId);
      await onChanged();
    } catch (error) {
      setFollowErrorMessage(errorMessageOf(error));
    } finally {
      setSymbolBeingFollowed(null);
    }
  };

  const stopFollowing = async (followedStock: FollowedStock) => {
    await stopFollowingStock(followedStock.followedStockId);
    await onChanged();
  };

  return { symbolBeingFollowed, followErrorMessage, follow, stopFollowing };
}
