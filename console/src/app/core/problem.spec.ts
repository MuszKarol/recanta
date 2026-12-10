import { HttpErrorResponse } from '@angular/common/http';
import { problemMessage } from './problem';

describe('problemMessage', () => {
  it('prefers the problem detail', () => {
    const error = new HttpErrorResponse({
      status: 409,
      error: { detail: 'Already approved by stefan', code: 'CONFLICT' },
    });
    expect(problemMessage(error)).toBe('Already approved by stefan');
  });

  it('explains an unreachable server', () => {
    expect(problemMessage(new HttpErrorResponse({ status: 0 }))).toBe(
      'The server is not reachable',
    );
  });

  it('falls back to the status line', () => {
    expect(problemMessage(new HttpErrorResponse({ status: 502, statusText: 'Bad Gateway' }))).toBe(
      '502 Bad Gateway',
    );
  });
});
