import { config } from '@/lib/env';
import { TextSection } from './TextSection';

/** Who is responsible for the site. */
export function OperatorSection() {
  const { operatorName, contactEmail } = config;
  return (
    <TextSection title="Who runs this site">
      <p>
        {operatorName
          ? `FundPulse is operated by ${operatorName}.`
          : 'This copy of FundPulse is a development version and has no public operator.'}
      </p>
      {contactEmail && (
        <p>
          For questions, corrections and complaints, write to{' '}
          <a href={`mailto:${contactEmail}`}>{contactEmail}</a>.
        </p>
      )}
    </TextSection>
  );
}
