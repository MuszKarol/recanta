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
    expect(problemMessage(error)).toBe('Something went wrong on the server (500)');
  });

  it('explains an unreachable server', () => {
    expect(problemMessage(new HttpErrorResponse({ status: 0 }))).toBe(
      'The server is not reachable',
    );
  });

  it('explains a service that is down', () => {
    expect(
      problemMessage(new HttpErrorResponse({ status: 503, statusText: 'Unknown Error' })),
    ).toBe('The service is not reachable right now. Try again in a few seconds.');
  });

  it('names the status of a server error without a problem body', () => {
    expect(
      problemMessage(new HttpErrorResponse({ status: 500, statusText: 'Unknown Error' })),
    ).toBe('Something went wrong on the server (500)');
  });

  it('names the status of a rejected request without a problem body', () => {
    expect(problemMessage(new HttpErrorResponse({ status: 422 }))).toBe('Request failed (422)');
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
    expect(await blobProblemMessage(error)).toBe(
      'The service is not reachable right now. Try again in a few seconds.',
    );
  });
});
