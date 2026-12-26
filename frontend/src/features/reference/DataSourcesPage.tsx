import { Link } from 'react-router';
import { PageContainer } from '@/components/Page';
import { TextSection } from './TextSection';

interface PageProps {
  title: string;
  purpose: string;
}

/** Names no provider as connected, because that changes. The pages show the source of each figure themselves. */
export function DataSourcesPage({ title, purpose }: PageProps) {
  return (
    <PageContainer title={title} purpose={purpose}>
      <TextSection title="The rule for every source">
        <p>
          A source is used only after its owner has allowed it and that permission has been
          recorded. Until then, or when a permission ends, the page says that the data is missing.
          Nothing is filled in.
        </p>
        <p>
          The source and date of a figure are shown beside it. That is the place to look, because
          they can differ from fund to fund. The <Link to="/market">Market Overview</Link> page has
          the age of all data in one list.
        </p>
      </TextSection>
      <TextSection title="What kinds of data are used">
        <dl className="grid gap-3">
          <div>
            <dt>Official NAV and the list of funds</dt>
            <dd>
              Published once for each business day, in the evening or on the next morning. The value
              is never changed. A correction by the source is kept beside the earlier value.
            </dd>
          </div>
          <div>
            <dt>Portfolios</dt>
            <dd>
              Published by the fund houses from time to time, usually for the end of a month. They
              show what a fund held on that day, not what it holds now.
            </dd>
          </div>
          <div>
            <dt>Stock prices</dt>
            <dd>
              From a licensed exchange feed, which can be delayed. The page shows by how much, and
              the time of the newest price.
            </dd>
          </div>
          <div>
            <dt>Splits, dividends and other corporate actions</dt>
            <dd>
              Needed to tell a real price movement from a change in the number of shares. Without
              them there is no estimate from real prices.
            </dd>
          </div>
          <div>
            <dt>Index levels and the risk-free rate</dt>
            <dd>
              Needed for benchmark returns and for ratios such as Sharpe and beta. Those figures
              stay empty without a licensed source.
            </dd>
          </div>
          <div>
            <dt>Sectors</dt>
            <dd>
              The industry names in each fund house’s own portfolio file. Two fund houses can use
              different names for the same business.
            </dd>
          </div>
        </dl>
      </TextSection>
      <TextSection title="Invented data">
        <p>
          Test versions of FundPulse can show invented companies, funds and prices. Every page then
          says so. Such data is never mixed with real data without that notice.
        </p>
      </TextSection>
      <TextSection title="Reuse">
        <p>
          The data belongs to its owners. Showing it here does not give anyone else the right to
          collect, copy or publish it.
        </p>
        <p>
          FundPulse is built with free software and fonts.{' '}
          <a href="/licenses.txt">Their licences</a> are listed in one file.
        </p>
      </TextSection>
    </PageContainer>
  );
}
