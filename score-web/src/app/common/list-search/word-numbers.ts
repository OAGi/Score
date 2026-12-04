/**
 * The singular and plural forms of an English word, so that a search treats them as the same word.
 * The rules and the list of exceptions are those of `WordNumbers` of the server: change both together.
 */
const EXCEPTIONS: readonly (readonly [singular: string, plural: string])[] = [
  ['analysis', 'analyses'], ['axis', 'axes'], ['axe', 'axes'], ['basis', 'bases'], ['base', 'bases'],
  ['child', 'children'], ['criterion', 'criteria'], ['half', 'halves'], ['index', 'indices'], ['life', 'lives'],
  ['person', 'people'],
];

/** Words of the list that also have the plural that their ending tells. */
const ALSO_REGULAR: Readonly<Record<string, string>> = { index: 'indexes', person: 'persons' };

const exceptionSingulars = (plural: string) => EXCEPTIONS.filter(e => e[1] === plural).map(e => e[0]);
const exceptionPlurals = (singular: string) => EXCEPTIONS.filter(e => e[0] === singular).map(e => e[1]);

/**
 * The words that the given word may be the plural of, in lower case, guessed from its ending; none if it does not look
 * like a regular plural, or if it is a plural of the list of exceptions.
 */
export function regularSingulars(word: string): string[] {
  const w = word.toLowerCase();
  if (exceptionSingulars(w).length > 0) {
    return [];
  }
  const singulars = w === 'ids' ? ['id'] : [];
  // "status", "analysis", and "class" end with an "s" but are singular. Short words are mostly abbreviations.
  if (w.length < 4 || !w.endsWith('s') || /(ss|us|is)$/.test(w)) {
    return singulars;
  }
  if (w.endsWith('ies')) {
    return [...singulars, w.slice(0, -3) + 'y'];
  }
  if (/(sses|uses|xes|zes|ches|shes)$/.test(w)) {
    singulars.push(w.slice(0, -2));
  }
  if (!w.endsWith('sses')) {
    singulars.push(w.slice(0, -1));
  }
  return singulars;
}

/** The other forms that the list of exceptions gives for the word, or for the singular that its ending tells. */
export function exceptionForms(word: string): string[] {
  const w = word.toLowerCase();
  const forms = new Set([...exceptionSingulars(w), ...exceptionPlurals(w), ...regularSingulars(w).flatMap(exceptionPlurals)]);
  forms.delete(w);
  return [...forms];
}

function regularPlural(w: string): string {
  if (/[^aeiou]y$/.test(w)) {
    return w.slice(0, -1) + 'ies';
  }
  return /(s|x|z|ch|sh)$/.test(w) ? w + 'es' : w + 's';
}

/** The word itself followed by its other forms. */
export function wordForms(word: string): string[] {
  const w = word.toLowerCase();
  const singularsOfList = exceptionSingulars(w);
  const pluralsOfList = exceptionPlurals(w);
  if (singularsOfList.length > 0 || pluralsOfList.length > 0) {
    return [...new Set([w, ...singularsOfList, ...pluralsOfList, ...(ALSO_REGULAR[w] ? [ALSO_REGULAR[w]] : [])])];
  }
  const singulars = regularSingulars(w);
  return singulars.length === 0 ? [w, regularPlural(w)] :
    [...new Set([w, ...singulars, ...singulars.flatMap(exceptionPlurals)])];
}
