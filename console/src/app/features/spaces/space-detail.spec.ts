import { fileName } from './space-detail';

describe('fileName', () => {
  it('keeps the last segment of a storage key', () => {
    expect(fileName('s3://recanta-raw/acme/doc_1/ver_1/travel.txt')).toBe('travel.txt');
  });

  it('keeps a key without slashes as it is', () => {
    expect(fileName('upload.pdf')).toBe('upload.pdf');
  });

  it('keeps a key that ends in a slash', () => {
    expect(fileName('s3://bucket/folder/')).toBe('s3://bucket/folder/');
  });
});
