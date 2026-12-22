/** Last path segment of a storage key, for display; the full key stays in the tooltip. */
export function fileName(source: string): string {
  return source.slice(source.lastIndexOf('/') + 1) || source;
}
