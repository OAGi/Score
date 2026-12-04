/** A value that the server fills in a mail template, written ${name} in it. */
export interface MailTemplatePlaceholder {
  name: string;
  description: string;
  sample: string;
}

export interface MailTemplateInfo {
  name: string;
  title: string;
  subject: string;
  contentType: string;
  template: string;
  placeholders: MailTemplatePlaceholder[];
}

export const MAIL_CONTENT_TYPES = [
  { value: 'text/html', label: 'HTML' },
  { value: 'text/plain', label: 'Plain text' }
];

/** The longest subject the server stores. */
export const MAX_SUBJECT_LENGTH = 200;

/** A template as it is being edited: what is stored, and what the administrator has typed since. */
export interface EditableMailTemplate {
  saved: MailTemplateInfo;
  subject: string;
  contentType: string;
  template: string;
  /** The body with sample values in the placeholders, from the server. */
  preview: string;
}

/** Names of the ${placeholders} in the text, in the order they appear, once each. Same rule as the server's. */
export function placeholdersIn(text: string): string[] {
  const names: string[] = [];
  for (const match of text.matchAll(/(?<!\$)\$\{\s*([^}:\s]*)/g)) {
    if (!names.includes(match[1])) {
      names.push(match[1]);
    }
  }
  return names;
}

/** A mistake in a placeholder of the text, and where it is. */
export interface PlaceholderProblem {
  from: number;
  to: number;
  kind: 'unknown' | 'unclosed';
  /** The name that the mail does not fill. */
  name?: string;
  message: string;
}

/** The placeholders of the text that are not closed, or that the mail does not fill, in the order they appear. */
export function placeholderProblems(text: string, known: string[]): PlaceholderProblem[] {
  const problems: PlaceholderProblem[] = [];
  for (const match of text.matchAll(/(?<!\$)\$\{/g)) {
    const from = match.index;
    const close = text.indexOf('}', from + 2);
    const nextOpening = text.indexOf('${', from + 2);
    if (close === -1 || (nextOpening !== -1 && nextOpening < close)) {
      problems.push({ from, to: from + 2, kind: 'unclosed', message: 'This placeholder is not closed: add }.' });
      continue;
    }
    const name = text.slice(from + 2, close).split(':')[0].trim();
    if (!known.includes(name)) {
      problems.push({
        from, to: close + 1, kind: 'unknown', name,
        message: 'This mail does not fill ${' + name + '}. Use one of the placeholders listed under the content.'
      });
    }
  }
  return problems;
}

/** What is wrong with the template as typed; empty when it can be saved. */
export function mailTemplateErrors(t: EditableMailTemplate): { subject?: string; template?: string } {
  const errors: { subject?: string; template?: string } = {};
  if (!t.subject.trim()) {
    errors.subject = 'Enter a subject.';
  } else if (t.subject.length > MAX_SUBJECT_LENGTH) {
    errors.subject = `The subject can have at most ${MAX_SUBJECT_LENGTH} characters.`;
  }
  if (!t.template.trim()) {
    errors.template = 'Enter the content.';
  } else {
    const problems = placeholderProblems(t.template, t.saved.placeholders.map(p => p.name));
    const unknown = [...new Set(problems.filter(p => p.kind === 'unknown').map(p => '${' + p.name + '}'))];
    const messages: string[] = [];
    if (unknown.length > 0) {
      messages.push('This mail does not fill: ' + unknown.join(', ') + '.');
    }
    if (problems.some(p => p.kind === 'unclosed')) {
      messages.push('A placeholder is not closed: add }.');
    }
    if (messages.length > 0) {
      errors.template = messages.join(' ');
    }
  }
  return errors;
}

export function isMailTemplateChanged(t: EditableMailTemplate): boolean {
  return t.subject !== t.saved.subject || t.contentType !== t.saved.contentType || t.template !== t.saved.template;
}
