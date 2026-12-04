import { Route } from '@angular/router';
import { BIE_MANAGEMENT_ROUTES } from './bie-management.routes';

/** The first route that takes a path wins, so what 'profile_bie/:id' would take must come after the other screens. */
describe('BIE_MANAGEMENT_ROUTES', () => {
  function paths(): string[] {
    return (BIE_MANAGEMENT_ROUTES as Route[]).map(r => r.path ?? '');
  }

  it('puts the OpenAPI Document screens before the BIE of an id', () => {
    const all = paths();
    expect(all).toContain('profile_bie/express/oas_doc');
    expect(all.indexOf('profile_bie/express/oas_doc')).toBeLessThan(all.indexOf('profile_bie'));
  });

  it('puts the Express BIE screen before the BIE of an id', () => {
    const all = paths();
    expect(all.indexOf('profile_bie/express')).toBeLessThan(all.indexOf('profile_bie'));
  });
});
