import { Grant } from '../../core/api/grants';

const DAY = 86_400_000;

/** grant-service renews active, suspended and expired grants; the successor starts as a new request. */
export function canRenew(g: Grant): boolean {
  return g.status === 'ACTIVE' || g.status === 'SUSPENDED' || g.status === 'EXPIRED';
}

/** A renewal must outlast the current grant, so its term starts at the later of now and the old expiry. */
export function renewalExpiry(g: Grant, days: number, now: Date): string {
  const start = Math.max(now.getTime(), Date.parse(g.expiresAt));
  return new Date(start + days * DAY).toISOString();
}

export function expiresSoon(g: Grant, now: Date, withinDays = 14): boolean {
  const left = Date.parse(g.expiresAt) - now.getTime();
  return g.status === 'ACTIVE' && left >= 0 && left <= withinDays * DAY;
}
