import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { RecallApi } from '../../core/api/recalls';
import { RemediationApi } from '../../core/api/remediations';
import { AuthService } from '../../core/auth';
import { RecallDetail } from './recall-detail';
import { recall } from '../../../testing/recalls';

describe('RecallDetail', () => {
  const impact = {
    impactId: 'imp_1',
    hash: 'b'.repeat(64),
    targets: [
      { spaceId: 'spc_1', documentId: 'doc_1', versionId: 'ver_1', chunkIds: ['chk_1'] },
      {
        spaceId: 'spc_2',
        documentId: 'doc_9',
        versionId: 'ver_9',
        chunkIds: [],
        depth: 1,
        viaAnswerIds: ['ans_1'],
      },
    ],
    summary: {
      agents: 2,
      users: 14,
      external: 1,
      answers: 31,
      citedAnswers: 20,
      artifacts: 3,
      requests: 40,
      dataSubjects: 0,
      dataCategories: [],
      exposureCounts: { DELIVERED: 15 },
      depthReached: 1,
      truncated: false,
    },
    computedAt: '2026-12-01T10:01:00Z',
  };

  function render(status: 'ASSESSED' | 'NOTIFYING', userId: string) {
    const api = {
      get: vi.fn(() => of(recall({ status }))),
      impact: vi.fn(() => of(impact)),
      exposures: vi.fn(() => of({ items: [], page: 0, size: 25, total: 0 })),
      revocations: vi.fn(() => of([])),
      notifications: vi.fn(() => of([])),
      approve: vi.fn(() => of(recall({ status }))),
      sample: vi.fn(() =>
        of({ subject: 'Correction (rcl_1)', body: 'Please do not rely on that answer.' }),
      ),
    };
    TestBed.configureTestingModule({
      imports: [RecallDetail],
      providers: [
        provideRouter([]),
        { provide: RecallApi, useValue: api },
        { provide: RemediationApi, useValue: { forRecall: () => of([]) } },
        { provide: AuthService, useValue: { userId: signal(userId) } },
      ],
    });
    const fixture = TestBed.createComponent(RecallDetail);
    fixture.componentRef.setInput('id', 'rcl_1');
    fixture.detectChanges();
    return { fixture, api, el: fixture.nativeElement as HTMLElement };
  }

  function button(el: HTMLElement, label: string): HTMLButtonElement | undefined {
    return [...el.querySelectorAll('button')].find((b) => b.textContent?.trim() === label);
  }

  it('shows the reach and lets another person approve', async () => {
    const { fixture, api, el } = render('ASSESSED', 'stefan');
    await fixture.whenStable();

    expect(el.textContent).toContain('14');
    expect(el.textContent).toContain('2 versions in scope');
    expect(el.textContent).toContain('(1 derived from answers)');
    expect(el.textContent).toContain('still needed: steward, space owner');
    button(el, 'Approve')!.click();
    expect(api.approve).toHaveBeenCalledWith('rcl_1');
  });

  it('hides approval from the person who opened the recall', async () => {
    const { fixture, el } = render('ASSESSED', 'olga');
    await fixture.whenStable();

    expect(button(el, 'Approve')).toBeUndefined();
    expect(button(el, 'Cancel recall')).toBeDefined();
  });

  it('stops refreshing while the tab is hidden and catches up when it is shown', () => {
    vi.useFakeTimers();
    let hidden = false;
    const visibility = vi.spyOn(document, 'hidden', 'get').mockImplementation(() => hidden);
    try {
      const { api } = render('NOTIFYING', 'stefan');
      const loads = api.get.mock.calls.length;

      vi.advanceTimersByTime(10_000);
      expect(api.get).toHaveBeenCalledTimes(loads + 1);

      hidden = true;
      vi.advanceTimersByTime(60_000);
      expect(api.get).toHaveBeenCalledTimes(loads + 1);

      hidden = false;
      document.dispatchEvent(new Event('visibilitychange'));
      expect(api.get).toHaveBeenCalledTimes(loads + 2);
    } finally {
      visibility.mockRestore();
      vi.useRealTimers();
    }
  });

  it('requires a preview before notifications can be sent', async () => {
    const { fixture, el } = render('NOTIFYING', 'stefan');
    await fixture.whenStable();

    expect(button(el, 'Approve and send')!.disabled).toBe(true);
    button(el, 'Preview email')!.click();
    await fixture.whenStable();
    expect(el.textContent).toContain('Correction (rcl_1)');
    expect(button(el, 'Approve and send')!.disabled).toBe(false);
  });
});
