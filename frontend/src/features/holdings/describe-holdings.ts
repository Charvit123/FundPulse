import type { AssetClass, Holding, HoldingsUnavailable, StockMatch } from './holdings-data';

const assetClasses: Record<AssetClass, string> = {
  EQUITY: 'Equity',
  FOREIGN_EQUITY: 'Foreign equity',
  DEBT: 'Debt',
  MONEY_MARKET: 'Money market',
  DERIVATIVE: 'Derivatives',
  MUTUAL_FUND: 'Mutual fund units',
  REIT_INVIT: 'REITs and InvITs',
  CASH: 'Cash and receivables',
  OTHER: 'Other',
};

/** An unknown kind is said to be unknown, because it is never guessed. */
export const describeAssetClass = (assetClass: AssetClass | null): string =>
  assetClass ? assetClasses[assetClass] : 'Not classified';

const matches: Record<Exclude<StockMatch, 'MATCHED'>, string> = {
  UNMATCHED: 'No match found',
  AMBIGUOUS: 'Several matches',
  NO_ISIN: 'No ISIN disclosed',
  INVALID_ISIN: 'ISIN not valid',
  NOT_CHECKED: 'Not checked',
  NOT_APPLICABLE: 'Does not apply',
};

export function describeMatch({ stockMatch, symbol }: Holding): string {
  return stockMatch === 'MATCHED' ? (symbol ?? 'Matched') : matches[stockMatch];
}

/** Shares that should have a listed stock but have none. */
export const isUnmatched = ({ stockMatch }: Holding): boolean =>
  ['UNMATCHED', 'AMBIGUOUS', 'NO_ISIN', 'INVALID_ISIN'].includes(stockMatch);

export const unavailableTexts: Record<HoldingsUnavailable, { title: string; description: string }> =
  {
    AMC_NOT_COVERED: {
      title: 'Holdings of this fund house are not covered',
      description:
        'FundPulse has portfolio files from selected fund houses only. The fund house publishes its portfolios on its own website.',
    },
    NOT_PERMITTED: {
      title: 'These holdings cannot be shown',
      description: 'The source does not permit FundPulse to display its data.',
    },
    NOT_RECEIVED: {
      title: 'No portfolio of this fund has been received yet',
      description: 'It appears here after the portfolio file of the fund house has been read.',
    },
  };
