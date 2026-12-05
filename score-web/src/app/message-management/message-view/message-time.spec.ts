import { messageTime } from './message-time';

describe('messageTime', () => {
  const now = new Date(2026, 11, 4, 14, 30);

  it('shows only the time with how long ago for today', () => {
    expect(messageTime(new Date(2026, 11, 4, 11, 21), now)).toBe('11:21 AM (3 hours ago)');
    expect(messageTime(new Date(2026, 11, 4, 14, 29, 30), now)).toBe('2:29 PM (just now)');
    expect(messageTime(new Date(2026, 11, 4, 14, 0), now)).toBe('2:00 PM (30 minutes ago)');
  });

  it('adds the day for an earlier day', () => {
    expect(messageTime(new Date(2026, 11, 3, 11, 21), now)).toBe('Dec 3, 11:21 AM (1 day ago)');
  });

  it('adds the year for an earlier year', () => {
    expect(messageTime(new Date(2025, 11, 20, 9, 5), now)).toBe('Dec 20, 2025, 9:05 AM (11 months ago)');
  });

  it('treats a time a little ahead of the clock as just now', () => {
    expect(messageTime(new Date(2026, 11, 4, 14, 31), now)).toBe('2:31 PM (just now)');
  });

  it('says only the time for a time that is far ahead', () => {
    expect(messageTime(new Date(2026, 11, 4, 20, 0), now)).toBe('8:00 PM');
    expect(messageTime(new Date(2026, 11, 5, 9, 0), now)).toBe('Dec 5, 9:00 AM');
  });

  it('shows nothing for a time that is not valid', () => {
    expect(messageTime('nope', now)).toBe('');
  });
});
