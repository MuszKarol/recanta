import { HttpErrorResponse } from '@angular/common/http';

/** Message from an RFC 9457 problem response, or a generic one. */
export function problemMessage(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    const body = error.error as { detail?: unknown; title?: unknown } | null;
    if (body && typeof body === 'object') {
      const text = [body.detail, body.title].find((v) => typeof v === 'string' && v !== '');
      if (typeof text === 'string') {
        return text;
      }
    }
    return statusMessage(error.status);
  }
  return error instanceof Error ? error.message : String(error);
}

function statusMessage(status: number): string {
  switch (status) {
    case 0:
      return 'The server is not reachable';
    case 401:
      return 'Your session has expired. Sign in again.';
    case 403:
      return 'You do not have permission to do this';
    case 404:
      return 'Not found';
    case 502:
    case 503:
    case 504:
      return 'The service is not reachable right now. Try again in a few seconds.';
    default:
      return status >= 500
        ? `Something went wrong on the server (${status})`
        : `Request failed (${status})`;
  }
}

/** Like {@link problemMessage} for requests that expect a blob, whose error body arrives as a Blob too. */
export async function blobProblemMessage(error: unknown): Promise<string> {
  if (error instanceof HttpErrorResponse && error.error instanceof Blob) {
    try {
      const body = JSON.parse(await error.error.text()) as unknown;
      return problemMessage(
        new HttpErrorResponse({ ...error, error: body, url: error.url ?? undefined }),
      );
    } catch {
      return problemMessage(
        new HttpErrorResponse({ ...error, error: null, url: error.url ?? undefined }),
      );
    }
  }
  return problemMessage(error);
}
