import { useOutletContext } from 'react-router';
import type { Fund } from '@/features/funds/fund-data';

/** What FundPage gives to its sections. */
export interface FundContext {
  fund: Fund;
  schemeCode: string;
}

export const useFundContext = () => useOutletContext<FundContext>();
