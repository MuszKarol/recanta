import { HttpErrorResponse } from '@angular/common/http';
import { blobProblemMessage, problemMessage } from './problem';

describe('problemMessage', () => {
  it('prefers the problem detail', () => {
    const error = new HttpErrorResponse({
      status: 409,
      error: { detail: 'Already approved by stefan', code: 'CONFLICT' },
    });
    expect(problemMessage(error)).toBe('Already approved by stefan');
  });

  it('ignores a detail that is not text', () => {
    const error = new HttpErrorResponse({
      status: 500,
      statusText: 'Error',
      error: { detail: 42 },
    });
    expect(problemMessage(error)).toBe('500 Error');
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

describe('blobProblemMessage', () => {
  it('reads the detail of a problem that arrived as a blob', async () => {
    const body = new Blob([JSON.stringify({ detail: 'The archived file is missing' })], {
      type: 'application/problem+json',
    });
    const error = new HttpErrorResponse({ status: 410, statusText: 'Gone', error: body });
    expect(await blobProblemMessage(error)).toBe('The archived file is missing');
  });

  it('falls back to the status line for a blob that is not JSON', async () => {
    const error = new HttpErrorResponse({
      status: 502,
      statusText: 'Bad Gateway',
      error: new Blob(['<html>']),
    });
    expect(await blobProblemMessage(error)).toBe('502 Bad Gateway');
  });
});
