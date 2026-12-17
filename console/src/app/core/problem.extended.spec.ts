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

  it.each([0, 400, 401, 403, 404, 409, 413, 415, 429, 500, 502, 503])(
    'describes status %s without a body',
    (status) => {
      const message = problemMessage(
        new HttpErrorResponse({ status, statusText: 'X', error: null }),
      );
      expect(message).toBe(status === 0 ? 'The server is not reachable' : `${status} X`);
    },
  );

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
