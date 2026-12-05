import { base64Decode, base64Encode } from './utility';

describe('base64Decode', () => {
  it('reads a space as the "+" that a router turned into a space', () => {
    const encoded = base64Encode('>>>');
    expect(encoded).toContain('+');
    expect(base64Decode(encoded.replace(/\+/g, ' '))).toBe('>>>');
  });

  it('decodes a text that has no "+"', () => {
    expect(base64Decode(base64Encode('name=abc'))).toBe('name=abc');
  });
});
