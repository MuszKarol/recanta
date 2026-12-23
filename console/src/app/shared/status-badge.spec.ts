import { statusLabel, toneOf } from './status-badge';

describe('status label', () => {
  it('reads enum values as sentence case words', () => {
    expect(statusLabel('MONITORING')).toBe('Monitoring');
    expect(statusLabel('NOT_APPLICABLE')).toBe('Not applicable');
  });

  it('colours statuses by meaning', () => {
    expect(toneOf('PUBLISHED')).toBe('ok');
    expect(toneOf('STALLED')).toBe('bad');
    expect(toneOf('PENDING')).toBe('warn');
    expect(toneOf('SOMETHING_NEW')).toBe('neutral');
  });
});
