import { DocumentDetails, VersionScreening } from '../../core/api/catalog';

export function screeningFor(d: DocumentDetails, versionId: string): VersionScreening | undefined {
  return (d.screenings ?? []).find((s) => s.versionId === versionId);
}

export function residualTotal(s: VersionScreening): number {
  return Object.values(s.residualPii).reduce((a, b) => a + b, 0);
}
