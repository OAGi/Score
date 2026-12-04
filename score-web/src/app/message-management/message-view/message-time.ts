const MINUTE = 60_000;
const HOUR = 60 * MINUTE;
const DAY = 24 * HOUR;

/** How far ahead of the browser's clock a time may be, for the clocks of the server and the browser not to agree exactly. */
const CLOCK_SKEW = 2 * MINUTE;

function ago(elapsed: number): string {
  const unit = (count: number, name: string) => `${count} ${name}${count === 1 ? '' : 's'} ago`;
  if (elapsed < MINUTE) {
    return 'just now';
  }
  if (elapsed < HOUR) {
    return unit(Math.floor(elapsed / MINUTE), 'minute');
  }
  if (elapsed < DAY) {
    return unit(Math.floor(elapsed / HOUR), 'hour');
  }
  if (elapsed < 30 * DAY) {
    return unit(Math.floor(elapsed / DAY), 'day');
  }
  if (elapsed < 365 * DAY) {
    return unit(Math.floor(elapsed / (30 * DAY)), 'month');
  }
  return unit(Math.floor(elapsed / (365 * DAY)), 'year');
}

/**
 * The time of a message as a mail client shows it: only the time for today ({@code 11:21 AM (3 hours ago)}), the day too for
 * an earlier day ({@code Dec 3, 11:21 AM (1 day ago)}), and the year as well for an earlier year. A time that is
 * in the future (beyond the difference of the clocks) has no "ago".
 */
export function messageTime(when: Date | string | number, now: Date = new Date()): string {
  const date = new Date(when);
  if (isNaN(date.getTime())) {
    return '';
  }
  const options: Intl.DateTimeFormatOptions = { hour: 'numeric', minute: '2-digit' };
  if (date.toDateString() !== now.toDateString()) {
    options.month = 'short';
    options.day = 'numeric';
    if (date.getFullYear() !== now.getFullYear()) {
      options.year = 'numeric';
    }
  }
  const elapsed = now.getTime() - date.getTime();
  const text = date.toLocaleString('en-US', options);
  // A time that is further ahead than the clocks can differ is not "just now": say only the time.
  return elapsed < -CLOCK_SKEW ? text : `${text} (${ago(Math.max(0, elapsed))})`;
}
