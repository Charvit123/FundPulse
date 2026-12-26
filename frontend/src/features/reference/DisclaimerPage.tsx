import { EstimateDisclaimer } from '@/components/EstimateDisclaimer';
import { PageContainer } from '@/components/Page';
import { OperatorSection } from './OperatorSection';
import { TextSection } from './TextSection';

interface PageProps {
  title: string;
  purpose: string;
}

export function DisclaimerPage({ title, purpose }: PageProps) {
  return (
    <PageContainer title={title} purpose={purpose}>
      <TextSection title="Information, not advice">
        <p>
          FundPulse shows information about Indian mutual funds and figures calculated from it. It
          does not know you, your goals or your finances. Nothing here is investment, tax or legal
          advice, or a recommendation to buy, hold or sell anything.
        </p>
        <p>
          The order of a list is no rating. A fund that appears first, or that you find in a
          comparison, is not better for that reason.
        </p>
        <p>
          <strong>
            Mutual fund investments are subject to market risks. Read all scheme related documents
            carefully.
          </strong>{' '}
          Past performance does not show how a fund will do in the future.
        </p>
      </TextSection>
      <TextSection title="Indicative NAV is an estimate">
        <EstimateDisclaimer />
        <p>
          It is worked out from the last portfolio that the fund house disclosed and from stock
          prices that can be delayed. The fund may have bought or sold since then. The official NAV,
          which the fund house publishes, is the one that counts.
        </p>
      </TextSection>
      <TextSection title="No sales and no transactions">
        <p>
          You cannot invest, redeem or place an order here. FundPulse is not a fund house,
          distributor, broker, exchange or investment adviser.
        </p>
      </TextSection>
      <TextSection title="No approval or connection">
        <p>
          FundPulse does not claim to be registered with, approved by or connected to SEBI, AMFI, a
          stock exchange, an index provider or a fund house. Names and trademarks belong to their
          owners and are used only to say what a figure is about.
        </p>
      </TextSection>
      <TextSection title="Errors and delays">
        <p>
          Data can be late, incomplete or wrong, at its source or here. Each figure has a date and a
          source, and missing data is named instead of guessed. Check anything that matters to you
          with the fund house before you act on it.
        </p>
      </TextSection>
      <OperatorSection />
    </PageContainer>
  );
}
