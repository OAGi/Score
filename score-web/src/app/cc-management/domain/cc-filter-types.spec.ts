import { ccFilterTypesOfUrl, defaultCcFilterTypes } from './cc-filter-types';

describe('ccFilterTypesOfUrl', () => {
  const chosen = defaultCcFilterTypes().map(e => ({ ...e, selected: e.name !== 'BCCP' }));
  const selected = (types: { name: string, selected: boolean }[]) => types.filter(e => e.selected).map(e => e.name);

  it('shows the types that the URL names, whatever the user chose', () => {
    expect(selected(ccFilterTypesOfUrl(chosen, ['ACC', 'ASCCP', 'BCCP']))).toEqual(['ACC', 'ASCCP', 'BCCP']);
    expect(selected(ccFilterTypesOfUrl(chosen, ['BCCP']))).toEqual(['BCCP']);
  });

  it('leaves the choice of the user as it is', () => {
    ccFilterTypesOfUrl(chosen, ['BCCP']);
    expect(selected(chosen)).toEqual(['ACC', 'ASCCP']);
  });

  it('keeps the choice of the user when the URL names no type', () => {
    expect(ccFilterTypesOfUrl(chosen, [])).toBe(chosen);
    expect(ccFilterTypesOfUrl(chosen, undefined)).toBe(chosen);
  });
});
