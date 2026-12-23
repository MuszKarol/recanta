import AxeBuilder from '@axe-core/playwright';
import { Page } from '@playwright/test';
import { expect, test } from './fixtures';
import { fillEveryPage } from './pages';

const PAGES = {
  recalls: '/recalls',
  'recall-new': '/recalls/new',
  recall: '/recalls/rcl_1',
  remediation: '/remediations/rmd_1',
  reviews: '/reviews',
  grants: '/grants',
  spaces: '/spaces',
  space: '/spaces/spc_1',
  document: '/documents/doc_1',
  connectors: '/connectors',
  pipeline: '/pipeline',
  'breach-reports': '/breach-reports',
  'breach-report': '/breach-reports/brp_1',
  'notification-templates': '/notification-templates',
  'usage-trace': '/audit',
  'action-log': '/actions',
};

test.use({
  now: new Date('2026-12-10T12:00:00Z'),
  timezoneId: 'UTC',
  locale: 'en-GB',
  scopes:
    'openid recall:read recall:write recall:approve recall:dpo trace:read trace:verify audit:read',
});

async function open(page: Page, path: string): Promise<void> {
  await page.goto(path);
  await expect(page.locator('h1')).toBeVisible();
  await page.waitForLoadState('networkidle');
}

async function violations(page: Page): Promise<string[]> {
  const { violations } = await new AxeBuilder({ page })
    .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'])
    .analyze();
  return violations.flatMap((v) => v.nodes.map((n) => `${v.id}: ${n.target.join(' ')}`));
}

for (const [name, path] of Object.entries(PAGES)) {
  test(`${name} is accessible and looks as before`, async ({ page, api }) => {
    fillEveryPage(api);
    await open(page, path);

    await expect(page.locator('.alert-danger')).toHaveCount(0);
    expect(await violations(page)).toEqual([]);
    await expect(page).toHaveScreenshot(`${name}.png`, { fullPage: true });
  });

  test(`${name} fits a phone`, async ({ page, api }) => {
    await page.setViewportSize({ width: 390, height: 844 });
    fillEveryPage(api);
    await open(page, path);

    const overflow = await page.evaluate(
      () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
    );
    expect(overflow).toBe(0);
    expect(await violations(page)).toEqual([]);
  });
}
