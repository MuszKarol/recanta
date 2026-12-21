import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { Observable, of, throwError } from 'rxjs';
import { AuditApi, AuditEntry } from '../../core/api/audit';
import { ActionLog } from './action-log';

describe('ActionLog', () => {
  function render(events: () => Observable<unknown>) {
    TestBed.configureTestingModule({
      imports: [ActionLog],
      providers: [{ provide: AuditApi, useValue: { events, verify: vi.fn() } }],
    });
    const fixture = TestBed.createComponent(ActionLog);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  it('replaces the search with a no-access note when the token lacks the scope', () => {
    const el = render(() =>
      throwError(() => new HttpErrorResponse({ status: 403, error: { detail: 'lacks scope' } })),
    );

    expect(el.textContent).toContain('No access');
    expect(el.querySelector('form')).toBeNull();
    expect(el.querySelector('[role="alert"]')).toBeNull();
  });

  it('keeps the search and shows other errors as an alert', () => {
    const el = render(() => throwError(() => new HttpErrorResponse({ status: 503 })));

    expect(el.querySelector('form')).not.toBeNull();
    expect(el.querySelector('[role="alert"]')?.textContent).toContain('not reachable');
  });

  it('lists entries', () => {
    const el = render(() =>
      of({
        entries: [
          {
            seq: 7,
            eventId: 'evt_1',
            occurredAt: '2026-12-01T10:00:00Z',
            recordedAt: '2026-12-01T10:00:01Z',
            service: 'grant-service',
            actorType: 'USER',
            actorId: 'anna',
            action: 'grant.approved',
            resourceType: 'grant',
            resourceId: 'gr_1',
            decision: null,
            traceId: null,
            attributes: {},
            hash: 'a'.repeat(64),
          } satisfies AuditEntry,
        ],
        nextBeforeSeq: null,
      }),
    );

    expect(el.querySelector('tbody')?.textContent).toContain('grant.approved');
  });
});
