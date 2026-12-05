import { describe, expect, it } from 'vitest';
import { buildNodeLink } from './node-link';

describe('buildNodeLink', () => {
  it('keeps the page path when the ID also appears in the port', () => {
    expect(buildNodeLink({ origin: 'http://localhost:4200', pathname: '/profile_bie/2' }, 2, 'Extension'))
      .toBe('http://localhost:4200/profile_bie/2/Extension');
    expect(buildNodeLink({ origin: 'http://localhost:4200', pathname: '/core_component/browser/asccp/42' }, 42, 'Extension'))
      .toBe('http://localhost:4200/core_component/browser/asccp/42/Extension');
  });

  it('keeps the page path when the ID also appears in the host', () => {
    expect(buildNodeLink({ origin: 'http://10.0.0.8:8080', pathname: '/core_component/acc/80' }, 80, 'a/b'))
      .toBe('http://10.0.0.8:8080/core_component/acc/80/a/b');
    expect(buildNodeLink({ origin: 'https://score4.example.com', pathname: '/core_component/bccp/4' }, 4, 'p'))
      .toBe('https://score4.example.com/core_component/bccp/4/p');
  });

  it('cuts the path of an opened node after the ID', () => {
    expect(buildNodeLink({ origin: 'http://localhost:4200', pathname: '/profile_bie/2/Extension/Child' }, 2, 'Other'))
      .toBe('http://localhost:4200/profile_bie/2/Other');
  });

  it('keeps the address when the ID is not a segment of the path', () => {
    expect(buildNodeLink({ origin: 'http://localhost', pathname: '/profile_bie/9' }, 2, 'p'))
      .toBe('http://localhost/profile_bie/9/p');
  });
});
