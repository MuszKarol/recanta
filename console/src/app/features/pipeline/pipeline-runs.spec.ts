import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { ListedRun, PipelineApi } from '../../core/api/pipeline';
import { PipelineRuns } from './pipeline-runs';

describe('PipelineRuns', () => {
  it('names the document and links to it', () => {
    const run: ListedRun = {
      versionId: 'ver_1',
      tenantId: 'acme',
      documentId: 'doc_1',
      title: 'Returns policy',
      number: 2,
      state: 'STALLED',
      stage: 'IN_REVIEW',
      reviewId: null,
      startedAt: '2026-12-01T10:00:00Z',
      updatedAt: '2026-12-01T10:00:00Z',
      stalledSince: '2026-12-01T10:00:00Z',
      finishedAt: null,
      steps: [],
    };
    TestBed.configureTestingModule({
      imports: [PipelineRuns],
      providers: [
        provideRouter([]),
        { provide: PipelineApi, useValue: { runs: vi.fn(() => of([run])) } },
      ],
    });
    const fixture = TestBed.createComponent(PipelineRuns);
    fixture.detectChanges();

    const link = (fixture.nativeElement as HTMLElement).querySelector('tbody a');
    expect(link?.textContent?.trim()).toBe('Returns policy v2');
    expect(link?.getAttribute('href')).toBe('/documents/doc_1');
  });
});
