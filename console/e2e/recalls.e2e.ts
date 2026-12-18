import { exposures, impact, recall } from './data';
import { API, FakeApi, expect, test } from './fixtures';

function detail(api: FakeApi, current: () => ReturnType<typeof recall>): void {
  api
    .on('GET', '/api/recalls/rcl_1', () => current())
    .on('GET', '/api/recalls/rcl_1/impact', () => impact())
    .on('GET', '/api/recalls/rcl_1/impact/exposures', () => exposures(3))
    .on('GET', /^\/api\/recalls\/rcl_1\/(revocations|notifications)$/, () => [])
    .on('GET', '/api/steward/remediations', () => []);
}

test('signs in and lists recalls', async ({ page, api }) => {
  api.on('GET', '/api/recalls', () => [
    recall(),
    recall({ recallId: 'rcl_2', type: 'LEAK', severity: 'CRITICAL', status: 'CONTAINED' }),
  ]);

  await page.goto('/');

  await expect(page).toHaveURL(/\/recalls$/);
  const rows = page.locator('tbody tr');
  await expect(rows).toHaveCount(2);
  await expect(rows.first()).toContainText('rcl_1');
  await expect(rows.nth(1)).toContainText('Critical');
  await expect(page.getByText('Sam Steward')).toBeVisible();
});

test('filters recalls by status on the server', async ({ page, api }) => {
  api.on('GET', '/api/recalls', (r) =>
    new URL(r.url()).searchParams.get('status') === 'CLOSED'
      ? [recall({ recallId: 'rcl_9', status: 'CLOSED' })]
      : [recall()],
  );
  await page.goto('/recalls');
  await expect(page.locator('tbody tr')).toHaveCount(1);

  await page.getByLabel('Status').selectOption({ label: 'Closed' });

  await expect(page.locator('tbody tr').first()).toContainText('rcl_9');
  expect(api.calls('GET', '/api/recalls').map((r) => new URL(r.url()).search)).toContain(
    '?status=CLOSED',
  );
});

test('says when there are no recalls', async ({ page, api }) => {
  api.on('GET', '/api/recalls', () => []);
  await page.goto('/recalls');
  await expect(page.getByText('No recalls')).toBeVisible();
});

test('opens a recall from the form and shows its reach', async ({ page, api }) => {
  let opened: Record<string, unknown> | undefined;
  api.on('POST', '/api/recalls', (r) => {
    opened = r.postDataJSON();
    return { status: 201, body: recall({ status: 'OPENED', impactId: null }) };
  });
  detail(api, () => recall());
  api.on('GET', '/api/recalls', () => []);

  await page.goto('/recalls/new');
  await page.getByLabel('Type').selectOption('LEAK');
  await page.getByLabel('Severity').selectOption('CRITICAL');
  await page.getByLabel('Reason').fill('  Customer list pasted into the FAQ  ');
  await page.getByLabel('Version ids').fill('ver_1, ver_2\nver_1');
  await page.getByRole('button', { name: 'Open recall' }).click();

  await expect(page).toHaveURL(/\/recalls\/rcl_1$/);
  expect(opened).toMatchObject({
    type: 'LEAK',
    severity: 'CRITICAL',
    reason: 'Customer list pasted into the FAQ',
    scope: { versionIds: ['ver_1', 'ver_2'], documentIds: [], spaceIds: [] },
    replacementVersionId: null,
    awarenessAt: null,
  });
});

test('refuses to submit a recall without reason or scope', async ({ page, api }) => {
  await page.goto('/recalls/new');
  await page.getByRole('button', { name: 'Open recall' }).click();

  await expect(page.getByText('A reason is required.')).toBeVisible();
  await expect(page.getByText('Give at least one version, document or space.')).toBeVisible();
  expect(api.calls('POST', '/api/recalls')).toHaveLength(0);
});

test('approves an assessed recall opened by someone else', async ({ page, api }) => {
  let current = recall();
  detail(api, () => current);
  api.on('POST', '/api/recalls/rcl_1/approve', () => {
    current = recall({
      status: 'APPROVED',
      approvals: [{ actorId: 'steward-1', role: 'STEWARD', approvedAt: '2026-12-10T10:00:00Z' }],
    });
    return current;
  });

  await page.goto('/recalls/rcl_1');
  await page.getByRole('button', { name: 'Approve' }).click();

  await expect(page.getByRole('button', { name: 'Approve' })).toHaveCount(0);
  expect(api.calls('POST', '/api/recalls/rcl_1/approve')).toHaveLength(1);
});

test('hides approval from the person who opened the recall', async ({ page, api }) => {
  detail(api, () => recall({ openedBy: 'steward-1' }));
  await page.goto('/recalls/rcl_1');
  await expect(page.getByRole('button', { name: 'Cancel recall' })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Approve' })).toHaveCount(0);
});

test('shows a refused approval as text, never as markup', async ({ page, api }) => {
  detail(api, () => recall());
  api.on('POST', '/api/recalls/rcl_1/approve', () => ({
    status: 403,
    body: {
      title: 'Forbidden',
      status: 403,
      detail: '<img src=x onerror="window.pwned=1">No role',
    },
  }));
  await page.goto('/recalls/rcl_1');
  await page.getByRole('button', { name: 'Approve' }).click();

  const alert = page.getByRole('alert');
  await expect(alert).toContainText('<img src=x onerror="window.pwned=1">No role');
  await expect(alert.locator('img')).toHaveCount(0);
  expect(
    await page.evaluate(() => (window as unknown as { pwned?: number }).pwned),
  ).toBeUndefined();
});

test('sends the access token to the API and nowhere else', async ({ page, api }) => {
  const elsewhere: (string | undefined)[] = [];
  page.on('request', (r) => {
    if (!r.url().startsWith(API)) {
      elsewhere.push(r.headers()['authorization']);
    }
  });
  api.on('GET', '/api/recalls', () => [recall()]);

  await page.goto('/recalls');
  await expect(page.locator('tbody tr')).toHaveCount(1);

  const call = api.calls('GET', '/api/recalls')[0];
  expect(call.headers()['authorization']).toMatch(/^Bearer [\w-]+\.[\w-]+\.[\w-]+$/);
  expect(elsewhere.filter(Boolean)).toEqual([]);
});
