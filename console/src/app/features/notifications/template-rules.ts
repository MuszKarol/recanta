/** Mirrors notification-service's TemplateText so mistakes show before saving. */
export const READ_LINK = 'readLink';
export const PLACEHOLDERS = [
  'recallId',
  'reason',
  'answers',
  'replacement',
  'openedAt',
  'severity',
  'corrections',
  READ_LINK,
];
export const MAX_SUBJECT = 200;
export const MAX_BODY = 10_000;

/** Values a preview fills in, so a reviewer sees a realistic message. */
export const SAMPLE_VALUES: Record<string, string> = {
  recallId: 'rcl_example',
  reason: 'The refund period changed from 30 to 14 days',
  answers: '3',
  replacement: 'Refund policy, version 2',
  openedAt: '2026-12-11 09:00 UTC',
  severity: 'MEDIUM',
  corrections: 'Answer ans_example:\nRefunds are possible within 14 days.',
};

const PLACEHOLDER = /\{\{\s*([A-Za-z]+)\s*}}/g;

export function templateProblems(subject: string, body: string): string[] {
  const s = subject.trim();
  const b = body.trim();
  const problems: string[] = [];
  if (!s || s.length > MAX_SUBJECT || s.includes('\n')) {
    problems.push(`Subject must be one line of 1 to ${MAX_SUBJECT} characters`);
  }
  if (!b || b.length > MAX_BODY) {
    problems.push(`Body must have 1 to ${MAX_BODY} characters`);
  }
  const unknown = [...`${s}\n${b}`.matchAll(PLACEHOLDER)]
    .map((m) => m[1])
    .filter((name) => !PLACEHOLDERS.includes(name));
  for (const name of new Set(unknown)) {
    problems.push(`Unknown placeholder {{${name}}}`);
  }
  if (![...b.matchAll(PLACEHOLDER)].some((m) => m[1] === READ_LINK)) {
    problems.push(`Body must contain {{${READ_LINK}}}`);
  }
  return problems;
}
