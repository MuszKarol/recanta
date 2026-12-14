import { statusLabel } from './status-badge';

describe('status label', () => {
  it('reads enum values as sentence case words', () => {
    expect(statusLabel('MONITORING')).toBe('Monitoring');
    expect(statusLabel('NOT_APPLICABLE')).toBe('Not applicable');
  });
});
