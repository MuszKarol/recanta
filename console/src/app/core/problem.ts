import { HttpErrorResponse } from '@angular/common/http';

/** Message from an RFC 9457 problem response, or a generic one. */
export function problemMessage(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    const body = error.error as { detail?: string; title?: string } | null;
    if (body && typeof body === 'object' && (body.detail || body.title)) {
      return body.detail ?? body.title ?? '';
    }
    return error.status === 0
      ? 'The server is not reachable'
      : `${error.status} ${error.statusText}`;
  }
  return error instanceof Error ? error.message : String(error);
}
