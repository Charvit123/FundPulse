import { PageContainer } from '@/components/Page';
import { OperatorSection } from './OperatorSection';
import { TextSection } from './TextSection';

interface PageProps {
  title: string;
  purpose: string;
}

/** Must match what the site does. docs/DEPLOYMENT_GUIDE.md, section Logs, has the other side of it. */
export function PrivacyPage({ title, purpose }: PageProps) {
  return (
    <PageContainer title={title} purpose={purpose}>
      <TextSection title="In short">
        <p>
          You do not need an account, and there is no place to enter personal or financial details.
          The public pages set no cookies. There are no advertisements, no visitor statistics and no
          scripts or fonts from other companies.
        </p>
      </TextSection>
      <TextSection title="What the server records">
        <p>For every request, the web server writes one line in its log. It has:</p>
        <ul>
          <li>your IP address and the time</li>
          <li>the address that was opened, including the funds and words you searched for</li>
          <li>the result, and the name and version that your browser sends</li>
        </ul>
        <p>
          The log is used to keep the site running, to find faults and to detect and investigate
          misuse. It is not used to recognise you or to build a profile. It is deleted after about
          one year. It can be handed to authorities when the law requires it.
        </p>
      </TextSection>
      <TextSection title="What stays in your browser">
        <p>
          If you choose the light or dark theme, your browser remembers it. This setting is never
          sent to the server, and it goes away when you clear the data of this site.
        </p>
        <p>
          Cookies are used only on the separate pages for the staff who operate the site, after they
          sign in.
        </p>
      </TextSection>
      <TextSection title="Who else can see it">
        <p>
          The company that hosts the server stores this data for the operator. It is not sold or
          given to advertisers. A link to another site opens that site, which has rules of its own.
        </p>
      </TextSection>
      <TextSection title="Your questions and rights">
        <p>
          You can ask what is stored about you, and ask for it to be corrected or deleted. Because
          the log has no names, please give your IP address and the time of your visit. Some entries
          may have to be kept for as long as the law requires.
        </p>
      </TextSection>
      <OperatorSection />
    </PageContainer>
  );
}
