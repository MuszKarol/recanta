import { Grant } from '../../core/api/grants';
import { canRenew, expiresSoon, renewalExpiry } from './grant-rules';

const NOW = new Date('2026-12-11T12:00:00Z');

function grant(status: Grant['status'], expiresAt: string): Grant {
  return {
    id: 'grt_1',
    agentId: 'support-bot',
    spaceIds: ['spc_1'],
    purposes: ['support'],
    maxLevel: 1,
    anonymization: 'PSEUDONYMIZED',
    allowedModels: [],
    maxChunks: 8,
    expiresAt,
    status,
    requestedBy: 'anna',
    approvals: [],
    statusReason: null,
    renewalOf: null,
    createdAt: '2026-09-01T00:00:00Z',
    updatedAt: '2026-09-01T00:00:00Z',
  };
}

describe('grant rules', () => {
  it('renews only grants that were once approved and are not revoked', () => {
    expect(canRenew(grant('ACTIVE', '2027-01-01T00:00:00Z'))).toBe(true);
    expect(canRenew(grant('SUSPENDED', '2027-01-01T00:00:00Z'))).toBe(true);
    expect(canRenew(grant('EXPIRED', '2026-12-01T00:00:00Z'))).toBe(true);
    expect(canRenew(grant('PENDING', '2027-01-01T00:00:00Z'))).toBe(false);
    expect(canRenew(grant('REVOKED', '2027-01-01T00:00:00Z'))).toBe(false);
  });

  it('starts a renewal at the old expiry while the grant still runs', () => {
    expect(renewalExpiry(grant('ACTIVE', '2027-01-01T00:00:00Z'), 30, NOW)).toBe(
      '2027-01-31T00:00:00.000Z',
    );
    expect(renewalExpiry(grant('EXPIRED', '2026-12-01T00:00:00Z'), 30, NOW)).toBe(
      '2027-01-10T12:00:00.000Z',
    );
  });

  it('flags active grants that end within two weeks', () => {
    expect(expiresSoon(grant('ACTIVE', '2026-12-20T00:00:00Z'), NOW)).toBe(true);
    expect(expiresSoon(grant('ACTIVE', '2027-02-01T00:00:00Z'), NOW)).toBe(false);
    expect(expiresSoon(grant('SUSPENDED', '2026-12-20T00:00:00Z'), NOW)).toBe(false);
  });
});
