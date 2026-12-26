import type { NoConcentration } from './sector-data';

export const noConcentrationTexts: Record<NoConcentration, string> = {
  NO_SHARES: 'This portfolio has no shares with a disclosed weight.',
  INDUSTRIES_INCOMPLETE:
    'Less than 95% of the shares, by weight, have a sector in the portfolio. Any of the others could change these figures, so they are not shown.',
};
