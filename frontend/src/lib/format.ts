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
