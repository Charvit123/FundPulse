const IST = 'Asia/Kolkata';

const dateFormat = new Intl.DateTimeFormat('en-US', {
  timeZone: IST,
  day: 'numeric',
  month: 'short',
  year: 'numeric',
});

const timeFormat = new Intl.DateTimeFormat('en-GB', {
  timeZone: IST,
  hour: '2-digit',
  minute: '2-digit',
  hourCycle: 'h23',
});

/** For example "24 Dec 2026". */
export function formatIstDate(instant: Date): string {
  const parts = Object.fromEntries(
    dateFormat.formatToParts(instant).map((part) => [part.type, part.value]),
  );
  return `${parts.day} ${parts.month} ${parts.year}`;
}

/** Formats a day such as "2026-12-24" as "24 Dec 2026", in every time zone. */
export function formatDay(day: string): string {
  return formatIstDate(new Date(`${day}T00:00:00+05:30`));
}

/** For example "14:20 IST". */
export function formatIstTime(instant: Date): string {
  return `${timeFormat.format(instant)} IST`;
}

/** The time alone when it is today in India, otherwise the date as well. */
export function formatIstMoment(instant: Date, now: Date): string {
  const date = formatIstDate(instant);
  const time = formatIstTime(instant);
  return date === formatIstDate(now) ? time : `${date}, ${time}`;
}

const percentFormat = new Intl.NumberFormat('en-IN', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
  signDisplay: 'exceptZero',
});

/** Formats a decimal text such as "4.1116" as "+4.11%". The text is rounded directly, not as a binary number. */
export function formatPercent(percent: string): string {
  return `${percentFormat.format(percent as Intl.StringNumericLiteral)}%`;
}

/** Formats a difference between two percentages, such as "1.5000" as "+1.50 points". */
export const formatPointChange = (points: string): string =>
  `${percentFormat.format(points as Intl.StringNumericLiteral)} points`;

const pointsFormat = new Intl.NumberFormat('en-IN', {
  minimumFractionDigits: 3,
  maximumFractionDigits: 3,
  signDisplay: 'exceptZero',
});

/** Formats a contribution in percentage points, such as "0.11449123" as "+0.114". The heading names the unit. */
export const formatPoints = (points: string): string =>
  pointsFormat.format(points as Intl.StringNumericLiteral);

const plainFormat = new Intl.NumberFormat('en-IN', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
  signDisplay: 'negative',
});
const smallFormat = new Intl.NumberFormat('en-IN', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 4,
  signDisplay: 'negative',
});
const quantityFormat = new Intl.NumberFormat('en-IN', { maximumFractionDigits: 6 });

/** Two decimals, or up to four where two would show a small amount as zero. */
function formatAmount(amount: string): string {
  const literal = amount as Intl.StringNumericLiteral;
  return (Math.abs(Number(amount)) < 0.005 ? smallFormat : plainFormat).format(literal);
}

/** Formats a share of a portfolio, such as "8.0149" as "8.01%". Unlike a return, it has no plus sign. */
export const formatWeight = (percent: string): string => `${formatAmount(percent)}%`;

/** Formats a number without a unit, such as a beta of "1.9902" as "1.99". */
export const formatRatio = formatAmount;

/** Formats rupees such as "502550000" as "50.26", in crore. The text is shifted directly, not divided. */
export const formatCrore = (rupees: string): string => formatAmount(`${rupees}e-7`);

/** Formats a number of shares or units, such as "100000" as "1,00,000". */
export const formatQuantity = (quantity: string): string =>
  quantityFormat.format(quantity as Intl.StringNumericLiteral);

/** Formats an estimated value in rupees, such as "31.5567" as "₹31.56". Official NAVs are shown as published. */
export const formatRupees = (rupees: string): string => `₹${formatAmount(rupees)}`;

const coverageFormat = new Intl.NumberFormat('en-IN', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
  roundingMode: 'floor',
});

/** Rounds down, so that coverage just below a limit never looks as if it reached it. */
export const formatCoverage = (percent: string): string =>
  `${coverageFormat.format(percent as Intl.StringNumericLiteral)}%`;
