import { moduleNameError } from './module-name';

describe('moduleNameError', () => {
  it.each(['a/b', 'a\\b', '..', '.', '. .', 'a:b', 'a*b', 'a?b', 'a"b', 'a<b', 'a>b', 'a|b', 'a\nb', 'a\u0000b', '../x'])(
    'refuses %j', name => {
      expect(moduleNameError(name)).not.toBeNull();
    });

  it.each(['Name', 'Name.xsd', 'a b', 'A_B-C', '..a', 'a..', 'a.b.c', 'OAGIS 10.12'])('accepts %j', name => {
    expect(moduleNameError(name)).toBeNull();
  });

  it('does not judge an empty name, which the forms handle as a missing value', () => {
    expect(moduleNameError('')).toBeNull();
    expect(moduleNameError(null)).toBeNull();
    expect(moduleNameError(undefined)).toBeNull();
  });

  it('names the kind in the message', () => {
    expect(moduleNameError('a/b', 'Module Set')).toContain('A Module Set name');
    expect(moduleNameError('a/b')).toContain('A module name');
  });
});
