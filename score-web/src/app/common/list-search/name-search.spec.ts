import { matchesName, rankByName, searchedDen } from './name-search';

const ranked = (query: string, names: string[]) =>
  rankByName(query, names.filter(name => matchesName(query, name)), name => [{ text: name, name }]);

describe('name search of the rows that the browser has', () => {
  it('finds joined words, and Identifier written as ID', () => {
    expect(matchesName('GetBOM', 'Get BOM. Get BOM')).toBe(true);
    expect(matchesName('PartyID', 'Party Identifier')).toBe(true);
    expect(matchesName('GenderCode', 'oacl_Gender Code')).toBe(true);
    // The "." between the parts of a DEN is kept, so a match does not run from one part into the next.
    expect(matchesName('DetailsParty', 'Details. Party')).toBe(false);
  });

  it('does not look for a short word in the joined words of a name', () => {
    // ASN is in AliasName only by chance, as the server search of the lists does not find it either.
    expect(matchesName('ASN', 'Alias Name')).toBe(false);
    expect(matchesName('ASN', 'Advance Ship Notice ASN')).toBe(true);
    expect(matchesName('asn', 'ASN Open')).toBe(true);
    // A word of five characters or more is still looked for in the joined words.
    expect(matchesName('AliasName', 'Alias Name')).toBe(true);
    expect(matchesName('Items', 'Item Master')).toBe(true);
  });

  it('takes the singular and the plural of a word as one word, also from the list of exceptions', () => {
    expect(matchesName('Items', 'Item Master')).toBe(true);
    expect(matchesName('People', 'Person Name')).toBe(true);
    expect(matchesName('Axis', 'X Axes')).toBe(true);
    expect(matchesName('Axis', 'Taxes')).toBe(false);
  });

  it('looks for every word in one of the names, and for a quoted query as it is written', () => {
    expect(matchesName('USD Dollar', 'USD', 'US Dollar')).toBe(true);
    expect(matchesName('USD Pound', 'USD', 'US Dollar')).toBe(false);
    expect(matchesName('"GetBOM"', 'Get BOM')).toBe(false);
    expect(matchesName('"get bom"', 'Get BOM')).toBe(true);
    expect(matchesName('  ', 'anything')).toBe(true);
  });

  it('lists the closest names first', () => {
    expect(ranked('ID', ['Incident', 'Party Identifier', 'Identifier', 'Identifier Set'])).toEqual(
      ['Identifier', 'Identifier Set', 'Party Identifier', 'Incident']);
    expect(ranked('Item', ['Line Item', 'Itemized Charge', 'Items', 'Item Master'])).toEqual(
      ['Items', 'Item Master', 'Line Item', 'Itemized Charge']);
  });

  it('scores a row by the closest of its names, and leaves a quoted search in the order of the rows', () => {
    const rows = [{ value: 'A', meaning: 'Australian Dollar' }, { value: 'Dollar', meaning: 'US' }];
    const namesOf = (row: typeof rows[0]) => [row.value, row.meaning].map(name => ({ text: name, name }));
    expect(rankByName('Dollar', rows, namesOf).map(r => r.value)).toEqual(['Dollar', 'A']);
    expect(rankByName('"Dollar"', rows, namesOf).map(r => r.value)).toEqual(['A', 'Dollar']);
  });

  it('takes the first part of a DEN as the name', () => {
    const dens = ['Acceptance Party. Party', 'Party. Details'];
    expect(rankByName('Party', dens, searchedDen)).toEqual(['Party. Details', 'Acceptance Party. Party']);
  });
});
