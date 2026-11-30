import { Fragment } from 'react';
import { Wallet } from 'lucide-react';
import { formatMoney } from '../../lib/format';
import { hasSeveralInvestors, useInvestors } from '../InvestorsContext';

/**
 * Each investor's free cash, the account owner first — with one investor, just "Cash": what a new investment would be
 * paid from, under the download line so that cash and picks are read together.
 */
export function FreeCash() {
  const investors = useInvestors();
  const namedCashes = hasSeveralInvestors(investors)
    ? investors.map((investor) => ({ key: investor.id, name: investor.name, cash: investor.cash }))
    : investors.map((investor) => ({ key: investor.id, name: 'Cash', cash: investor.cash }));
  return (
    <div className="flex flex-wrap items-center gap-x-3 gap-y-1 border-t bg-subtle px-5 py-3">
      <span className="inline-flex items-center gap-1.5 text-caption font-semibold text-muted">
        <Wallet size={14} aria-hidden="true" />
        Free cash
      </span>
      {namedCashes.map((namedCash, index) => (
        <Fragment key={namedCash.key}>
          {index > 0 && <span aria-hidden="true" className="text-faint">·</span>}
          <span className="inline-flex items-baseline gap-1.5">
            <span className="text-muted">{namedCash.name}</span>
            <span className="text-[15px] font-semibold">{formatMoney(namedCash.cash)}</span>
          </span>
        </Fragment>
      ))}
      <span className="ml-auto text-caption text-faint">What a new investment would be paid from</span>
    </div>
  );
}
