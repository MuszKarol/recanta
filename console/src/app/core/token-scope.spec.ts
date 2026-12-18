import { underApi } from './token-scope';

describe('underApi', () => {
  it('matches API requests and nothing that only shares its prefix', () => {
    const matches = underApi('https://api.test', 'https://console.test');
    expect(matches('https://api.test/api/recalls')).toBe(true);
    expect(matches('https://api.test.evil.test/api/recalls')).toBe(false);
    expect(matches('https://api.testing/api')).toBe(false);
  });

  it('limits a same-origin API to the console origin', () => {
    const matches = underApi('', 'https://console.test');
    expect(matches('/api/recalls')).toBe(true);
    expect(matches('https://evil.test/api/recalls')).toBe(false);
  });
});
