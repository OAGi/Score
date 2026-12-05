import { exceptionForms, regularSingulars, wordForms } from './word-numbers';

/**
 * The name search of the lists whose rows the browser has. A name matches, and the matches are ordered, as in the lists
 * that the server searches (`ContainsFilterBuilder.containsName` and `NameMatchScore`): change both together.
 */
export function isQuoted(query: string): boolean {
  return query.length > 2 && query.startsWith('"') && query.endsWith('"');
}

const compact = (s: string) => s.replace(/[ _-]/g, '');

/**
 * The shortest word that is also looked for in the words of a name joined: a short word is in the joined words by
 * chance, such as `ASN` in `AliasName`. The same number as `ContainsFilterBuilder.MIN_JOINED_LENGTH` of the server.
 */
const MIN_JOINED_LENGTH = 5;
/** The compact form with `Identifier` abbreviated to `ID`, as in XML names. */
const compactXmlName = (s: string) => compact(s.replace(/Identifier/g, 'ID'));

/** The words of the text in lower case, with one space before and after each word. */
const spacedWords = (s: string) => ' ' + s.toLowerCase().replace(/[._-]/g, ' ').replace(/ {2}/g, ' ') + ' ';

function containsWord(word: string, name: string): boolean {
  const lowerName = name.toLowerCase();
  const asWrittenOrSingular = [word, ...regularSingulars(word)].some(form => {
    const compactForm = compact(form).toLowerCase();
    return lowerName.includes(form.toLowerCase()) || (compactForm.length >= MIN_JOINED_LENGTH &&
      (compact(lowerName).includes(compactForm) || compactXmlName(name).toLowerCase().includes(compactForm)));
  });
  // The irregular forms match only where a word begins: "axes" is a part of "taxes".
  return asWrittenOrSingular || exceptionForms(word).some(form => spacedWords(name).includes(' ' + form));
}

/** Whether every word of the query is in one of the names. A quoted query is matched as it is written. */
export function matchesName(query: string, ...names: (string | null | undefined)[]): boolean {
  const q = query.trim();
  const given = names.filter((name): name is string => !!name);
  if (!q) {
    return true;
  }
  if (isQuoted(q)) {
    const unquoted = q.slice(1, -1).toLowerCase();
    return given.some(name => name.toLowerCase().includes(unquoted));
  }
  return q.split(/\s+/).every(word => given.some(name => containsWord(word, name)));
}

/** How a text matches a query, from the best to the worst: the `MatchType` of the server. */
enum MatchType {
  TEXT_EQUALS, NAME_EQUALS, NAME_EQUALS_IN_OTHER_NUMBER, NAME_STARTS_WITH, NAME_HAS_WORDS, NAME_HAS_WORD_PREFIXES,
  TEXT_HAS_WORDS, TEXT_HAS_WORD_PREFIXES, TEXT_CONTAINS, COMPACT_ONLY
}

/** A text that is searched, and the name in it, which is the text itself when names are searched. */
export interface SearchedName {
  text: string;
  name: string;
}

const splitJoinedWords = (s: string) => s.replace(/([a-z0-9])([A-Z])/g, '$1 $2').replace(/([A-Z])([A-Z][a-z])/g, '$1 $2');

const wordKey = (word: string) => word === 'identifier' ? 'id' : word === 'identifiers' ? 'ids' : word;

/** `spacedWords` with `identifier` counted as `id`. */
const wordKeys = (s: string) => spacedWords(s).split(' ').map(wordKey).join(' ');

function matchTypeOf(query: string, text: string, name: string): MatchType {
  const words = query.toLowerCase().split(/[ ._-]+/).filter(word => !!word);
  const keys = words.map(wordKey);
  const head = keys.slice(0, -1).map(key => key + ' ').join('');
  // The query as it is first, then with the other forms of its last word.
  const phrases = keys.length === 0 ? ['  '] : wordForms(keys[keys.length - 1]).map(form => ' ' + head + form + ' ');
  const equalsCompact = (q: string, s: string) => compact(s).toLowerCase() === compact(q).toLowerCase() ||
    compactXmlName(s).toLowerCase() === compact(q.replace(/Identifier/g, 'ID')).toLowerCase();

  if (equalsCompact(query, text) || wordKeys(text) === phrases[0]) {
    return MatchType.TEXT_EQUALS;
  }
  if (equalsCompact(query, name) || wordKeys(name) === phrases[0]) {
    return MatchType.NAME_EQUALS;
  }
  if (phrases.slice(1).some(phrase => wordKeys(name) === phrase) ||
      wordForms(compact(query)).slice(1).some(form => equalsCompact(form, name))) {
    return MatchType.NAME_EQUALS_IN_OTHER_NUMBER;
  }
  if (phrases.some(phrase => wordKeys(name).startsWith(phrase)) || startsWithJoinedWords(query, name)) {
    return MatchType.NAME_STARTS_WITH;
  }
  const hasWholeWords = (s: string) => keys.every(key => wordForms(key).some(form => wordKeys(s).includes(' ' + form + ' ')));
  const hasWordPrefixes = (s: string) => words.every(word => spacedWords(s).includes(' ' + word));
  if (hasWholeWords(name)) {
    return MatchType.NAME_HAS_WORDS;
  }
  if (hasWordPrefixes(name)) {
    return MatchType.NAME_HAS_WORD_PREFIXES;
  }
  if (hasWholeWords(text)) {
    return MatchType.TEXT_HAS_WORDS;
  }
  if (hasWordPrefixes(text)) {
    return MatchType.TEXT_HAS_WORD_PREFIXES;
  }
  return query.split(/\s+/).every(word => text.toLowerCase().includes(word.toLowerCase())) ?
    MatchType.TEXT_CONTAINS : MatchType.COMPACT_ONLY;
}

/** Whether the query is the first words of the name written together, such as `GetBOM` for `Get BOM Data Area`. */
function startsWithJoinedWords(query: string, name: string): boolean {
  const characters = Array.from(compact(query).toLowerCase());
  if (characters.length === 0) {
    return false;
  }
  const pattern = new RegExp('^' + characters.map(c => c.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')).join('[ _-]*') + '($|[ _-])');
  return pattern.test(name.toLowerCase()) || pattern.test(name.replace(/Identifier/g, 'ID').toLowerCase());
}

/** What the matches are compared by, the first value first; a smaller value is a better match. */
function scoreOf(query: string, searched: SearchedName): number[] {
  const q = splitJoinedWords(query.trim());
  const text = splitJoinedWords(searched.text);
  const name = splitJoinedWords(searched.name);
  const type = matchTypeOf(q, text, name);
  // The match of a type worse than this one may not be in the name, so the name must not order those.
  const byName = type <= MatchType.NAME_HAS_WORD_PREFIXES;
  return [type, byName ? name.trim().split(' ').length : 0, byName ? name.length : 0, text.length];
}

function compareScores(a: number[], b: number[]): number {
  const i = a.findIndex((value, index) => value !== b[index]);
  return i < 0 ? 0 : a[i] - b[i];
}

/**
 * The rows with the closest names first, and then by name. A row that has several names is as close as the closest of
 * those that match. A quoted query is matched as it is written, so it leaves the rows in their order.
 */
export function rankByName<T>(query: string, rows: readonly T[], namesOf: (row: T) => SearchedName[]): T[] {
  const q = query.trim();
  if (!q || isQuoted(q)) {
    return [...rows];
  }
  const noMatch = [Number.MAX_SAFE_INTEGER, 0, 0, 0];
  return rows.map(row => {
    const names = namesOf(row);
    const score = names.filter(n => !!n.text && matchesName(q, n.text))
      .map(n => scoreOf(q, n))
      .sort(compareScores)[0] ?? noMatch;
    return { row, score, name: names[0]?.text ?? '' };
  }).sort((a, b) => compareScores(a.score, b.score) || a.name.localeCompare(b.name))
    .map(ranked => ranked.row);
}

/** A DEN as it is searched: the first of its parts is the name of the component. */
export const searchedDen = (den: string): SearchedName[] => [{ text: den, name: den.split('. ')[0] }];
