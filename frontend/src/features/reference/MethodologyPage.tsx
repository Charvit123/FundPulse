import { Link } from 'react-router';
import { Card, CardHeader } from '@/components/Card';
import { EstimateDisclaimer } from '@/components/EstimateDisclaimer';
import { PageContainer } from '@/components/Page';
import { TextSection } from './TextSection';

interface PageProps {
  title: string;
  purpose: string;
}

/** A short form of docs/FINANCIAL_CALCULATIONS.md. A new version of a method there needs a change here. */
export function MethodologyPage({ title, purpose }: PageProps) {
  return (
    <PageContainer title={title} purpose={purpose}>
      <TextSection title="Official NAV">
        <p>
          The value of one unit of a fund, as published. FundPulse shows it unchanged with its date.
          A missing day stays missing.
        </p>
      </TextSection>
      <TextSection title="Indicative NAV, method EQ-1">
        <p>Only for open-ended funds that hold at least 85% Indian shares. In four steps:</p>
        <ol className="grid gap-1.5 [&>li]:list-decimal!">
          <li>
            Take the last disclosed portfolio, at most 45 days old, and move its weights to the
            previous closing prices.
          </li>
          <li>Multiply the weight of each share by its price change since the previous close.</li>
          <li>
            Add these up. Shares without a usable price are assumed to move like the average of the
            others, and cash is assumed not to move.
          </li>
          <li>Apply the result to the official NAV of the previous trading day.</li>
        </ol>
        <p>
          Example with invented figures: half of a fund rises by 1%, 40% of it falls by 0.5%, 5% has
          no price and 5% is cash. The first two parts give 0.50 − 0.20 = 0.30 points from 90 of 95
          percent in shares. The estimate is 0.30 × 95 ÷ 90 = +0.32%, with a coverage of 94.7%.
        </p>
        <p>
          <strong>Coverage</strong> is the part of the shares, by weight, with a usable price. Below
          95% the estimate is marked as partial. Below 85% there is none.
        </p>
        <p>
          <strong>What it leaves out:</strong> trades since the portfolio was disclosed, expenses,
          income, money flowing in and out, and the fund’s own valuation rules. How far past
          estimates were from the official NAV is on the <Link to="/accuracy">iNAV Accuracy</Link>{' '}
          page.
        </p>
        <EstimateDisclaimer className="text-muted" />
      </TextSection>
      <TextSection title="Returns, method PERF-1">
        <p>
          Calculated from official NAVs only. Up to one year, a return is the plain change: 100 to
          112.50 is +12.50%. For longer periods it is the return per year (CAGR): 100 to 133.10 in
          three years is +10% per year.
        </p>
        <p>
          If there is no NAV on the first day of a period, the last one before it is used, from at
          most five days earlier. Options that pay out income (IDCW) have no returns, because each
          payout lowers the NAV and there is no data on payouts.
        </p>
      </TextSection>
      <TextSection title="Risk, method RISK-1">
        <p>
          <strong>Standard deviation</strong> says how widely weekly returns varied, as a rate per
          year. <strong>Maximum drawdown</strong> is the largest fall from a high to a later low:
          120 to 90 is −25%.
        </p>
        <p>
          Sharpe, Sortino, alpha, beta and tracking error also need index levels or a risk-free
          rate. They stay empty while there is no licensed source. Factsheets often use monthly
          returns, so their figures can differ from these.
        </p>
      </TextSection>
      <TextSection title="Portfolios, overlap and sectors, methods PORT-2 and SECT-1">
        <p>
          <strong>Overlap</strong> adds up, for every Indian share that two funds both hold, the
          smaller of its two weights. If one fund has 6% in a share and the other 4%, that share
          adds 4 points.
        </p>
        <p>
          Changes between two portfolios compare two days. They can come from prices alone and do
          not show when, or whether, a fund manager traded.
        </p>
      </TextSection>
      <Card>
        <CardHeader title="Limits of all figures" />
        <p className="max-w-[72ch]">
          The figures describe the past or estimate the present. None of them predicts anything. The
          methods were written for FundPulse, so other sites can get slightly different results from
          the same data.
        </p>
      </Card>
    </PageContainer>
  );
}
