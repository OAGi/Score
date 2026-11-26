const FORBIDDEN_CHARACTERS = /[\\/:*?"<>|]/;
// eslint-disable-next-line no-control-regex
const CONTROL_CHARACTER = /[\u0000-\u001f\u007f-\u009f]/;

/**
 * Why a name of a module or of a Module Set cannot be used, or null when it can: the same rule as the server
 * (`ModuleNameRules`). The name becomes a part of a file path when the schemas are exported.
 */
export function moduleNameError(name: string | null | undefined, kind: 'module' | 'Module Set' = 'module'): string | null {
  if (!name) {
    return null;
  }
  const withoutSpaces = name.replace(/ /g, '');
  if (name === '.' || name === '..' || withoutSpaces === '.' || withoutSpaces === '..') {
    return `A ${kind} name cannot be '.' or '..'.`;
  }
  if (CONTROL_CHARACTER.test(name) || FORBIDDEN_CHARACTERS.test(name)) {
    return `A ${kind} name cannot contain control characters or any of / \\ : * ? " < > |`;
  }
  return null;
}
