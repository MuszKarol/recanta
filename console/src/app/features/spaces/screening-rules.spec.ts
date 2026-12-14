import { DocumentDetails, VersionScreening } from '../../core/api/catalog';
import { residualTotal, screeningFor } from './screening-rules';

function screening(versionId: string, residualPii: Record<string, number>): VersionScreening {
  return {
    tenantId: 'acme',
    versionId,
    screened: true,
    note: null,
    residualPii,
    summary: null,
    keywords: [],
    language: 'pl',
    suggestedClassification: null,
    screenedAt: '2026-12-14T10:00:00Z',
  };
}

describe('screening rules', () => {
  it('finds the screening of a version, also when the service sends none', () => {
    const d = { screenings: [screening('ver_1', {})] } as unknown as DocumentDetails;
    expect(screeningFor(d, 'ver_1')?.versionId).toBe('ver_1');
    expect(screeningFor(d, 'ver_2')).toBeUndefined();
    expect(screeningFor({} as DocumentDetails, 'ver_1')).toBeUndefined();
  });

  it('adds residual findings of every type', () => {
    expect(residualTotal(screening('ver_1', { PERSON: 2, PHONE: 1 }))).toBe(3);
    expect(residualTotal(screening('ver_1', {}))).toBe(0);
  });
});
