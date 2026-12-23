import { HttpErrorResponse } from '@angular/common/http';
import { blobProblemMessage, problemMessage } from './problem';

describe('problemMessage (extended)', () => {
  const hostile: unknown[] = [
    null,
    '',
    '<script>alert(1)</script>',
    [],
    [{ detail: 'x' }],
    42,
    true,
    { detail: 42 },
    { detail: '' },
    { title: '' },
    { detail: null, title: null },
    { __proto__: { detail: 'inherited' } },
    { detail: 'x'.repeat(1_000_000) },
    Object.create(null),
  ];

  it.each(hostile.map((body, i) => [i, body]))('returns a string for body #%s', (_, body) => {
    const error = new HttpErrorResponse({ status: 500, statusText: 'Server Error', error: body });
    expect(typeof problemMessage(error)).toBe('string');
  });

  it.each([
    [0, 'The server is not reachable'],
    [400, 'Request failed (400)'],
    [401, 'Your session has expired. Sign in again.'],
    [403, 'You do not have permission to do this'],
    [404, 'Not found'],
    [409, 'Request failed (409)'],
    [413, 'Request failed (413)'],
    [429, 'Request failed (429)'],
    [500, 'Something went wrong on the server (500)'],
    [502, 'The service is not reachable right now. Try again in a few seconds.'],
    [503, 'The service is not reachable right now. Try again in a few seconds.'],
  ])('describes status %s without a body', (status, expected) => {
    const error = new HttpErrorResponse({ status, statusText: 'X', error: null });
    expect(problemMessage(error)).toBe(expected);
  });

  it.each([undefined, null, 'text', 7, Symbol('s'), new Error('boom'), { message: 'm' }])(
    'handles non-HTTP errors: %s',
    (error) => {
      expect(typeof problemMessage(error)).toBe('string');
    },
  );

  it.each([
    '{"detail":"Too large"}',
    '{"title":"Bad"}',
    'not json',
    '',
    '{"detail":',
    '[]',
    'null',
    '\u0000\u0001',
  ])('reads blob bodies without throwing: %s', async (text) => {
    const error = new HttpErrorResponse({
      status: 400,
      statusText: 'Bad Request',
      error: new Blob([text]),
    });
    await expect(blobProblemMessage(error)).resolves.toEqual(expect.any(String));
  });
});
