import clsx from 'clsx';

/** Required wording from INSTRUCTIONS.md section 4. Do not edit, shorten or hide it. */
export const ESTIMATE_DISCLAIMER =
  'Indicative NAV is an estimate, not the official NAV published by the AMC. It is not a transaction price or a guarantee of the NAV applicable to any purchase or redemption.';

export function EstimateDisclaimer({ className }: { className?: string }) {
  return <p className={clsx('max-w-[86ch] text-note', className)}>{ESTIMATE_DISCLAIMER}</p>;
}
