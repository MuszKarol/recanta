import { recall } from './data';
import { expect, test } from './fixtures';

test('returns to the requested page after signing in', async ({ page, api }) => {
  api.on('GET', '/api/recalls', () => [recall({ status: 'CLOSED' })]);

  await page.goto('/recalls?from=email');

  await expect(page).toHaveURL(/\/recalls\?from=email$/);
  await expect(page).not.toHaveURL(/code=|state=/);
});

test('moves through the main navigation with the keyboard', async ({ page, api }) => {
  api.on('GET', '/api/recalls', () => []).on('GET', '/api/reviews', () => []);
  await page.goto('/recalls');
  await expect(page.getByText('No recalls')).toBeVisible();

  const nav = page.getByRole('navigation', { name: 'Main' });
  const reviews = nav.getByRole('link', { name: /Review/ }).first();
  await reviews.focus();
  await expect(reviews).toBeFocused();
  await page.keyboard.press('Enter');

  await expect(page).toHaveURL(/\/reviews/);
  await expect(reviews).toHaveAttribute('aria-current', 'page');
});

test('hides pages the token does not allow', async ({ page, api }) => {
  api.on('GET', '/api/recalls', () => []);
  await page.goto('/recalls');

  const nav = page.getByRole('navigation', { name: 'Main' });
  await expect(nav.getByRole('link', { name: 'Usage trace' })).toBeVisible();
  await expect(nav.getByRole('link', { name: 'Action log' })).toHaveCount(0);
});

test.describe('as an auditor', () => {
  test.use({ scopes: 'openid recall:read trace:read audit:read' });

  test('shows the action log', async ({ page, api }) => {
    api
      .on('GET', '/api/recalls', () => [])
      .on('GET', '/api/audit/events', () => ({ entries: [], nextBeforeSeq: null }));
    await page.goto('/recalls');

    await page.getByRole('link', { name: 'Action log' }).click();

    await expect(page.getByText('No actions recorded')).toBeVisible();
  });
});
