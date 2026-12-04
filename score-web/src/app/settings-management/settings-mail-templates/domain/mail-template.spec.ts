import { describe, expect, it } from 'vitest';
import {
  EditableMailTemplate,
  isMailTemplateChanged,
  mailTemplateErrors,
  MAX_SUBJECT_LENGTH,
  placeholderProblems,
  placeholdersIn
} from './mail-template';

function editable(values: Partial<EditableMailTemplate> = {}): EditableMailTemplate {
  const saved = {
    name: 'bie-ownership-transfer-acceptance', title: 'Acceptance', subject: 'Accepted', contentType: 'text/html',
    template: '<p>${bie_name}</p>',
    placeholders: [
      { name: 'bie_name', description: 'Name', sample: 'PO' },
      { name: 'recipientName', description: 'Recipient', sample: 'Bob' }
    ]
  };
  return { saved, subject: saved.subject, contentType: saved.contentType, template: saved.template, preview: '', ...values };
}

describe('placeholdersIn', () => {
  it('lists each placeholder once, and skips an escaped one', () => {
    expect(placeholdersIn('${a} ${ b } ${a} $${escaped} ${c:-fallback}')).toEqual(['a', 'b', 'c']);
    expect(placeholdersIn('no placeholder, $5 and {braces}')).toEqual([]);
  });
});

describe('mailTemplateErrors', () => {
  it('accepts what is stored', () => {
    expect(mailTemplateErrors(editable())).toEqual({});
  });

  it('needs a subject of at most the stored length', () => {
    expect(mailTemplateErrors(editable({ subject: '  ' })).subject).toBeTruthy();
    expect(mailTemplateErrors(editable({ subject: 'x'.repeat(MAX_SUBJECT_LENGTH + 1) })).subject).toBeTruthy();
    expect(mailTemplateErrors(editable({ subject: 'x'.repeat(MAX_SUBJECT_LENGTH) })).subject).toBeUndefined();
  });

  it('needs content, and names a placeholder that the mail does not fill', () => {
    expect(mailTemplateErrors(editable({ template: ' ' })).template).toBeTruthy();
    const message = mailTemplateErrors(editable({ template: '${bie_name} ${recipientName} ${typo} ${bieLink}' })).template;
    expect(message).toContain('${typo}');
    expect(message).toContain('${bieLink}');
    expect(message).not.toContain('bie_name');
  });
});

describe('placeholderProblems', () => {
  const known = ['bie_name', 'recipient'];

  it('finds a placeholder that the mail does not fill, with where it is', () => {
    const text = 'Hi ${recipient}, ${ typo } and ${bie_name:-x}';
    const problems = placeholderProblems(text, known);

    expect(problems.map(p => [p.kind, p.name])).toEqual([['unknown', 'typo']]);
    expect(text.slice(problems[0].from, problems[0].to)).toBe('${ typo }');
  });

  it('finds a placeholder that is not closed, also when another one starts before it ends', () => {
    expect(placeholderProblems('${recipient', known).map(p => p.kind)).toEqual(['unclosed']);
    expect(placeholderProblems('${recipient ${bie_name}', known).map(p => p.kind)).toEqual(['unclosed']);
    expect(placeholderProblems('a ${} b', known).map(p => p.name)).toEqual(['']);
  });

  it('leaves an escaped one and a text without placeholders alone', () => {
    expect(placeholderProblems('$${literal} and $5 and {braces}', known)).toEqual([]);
  });
});

describe('mailTemplateErrors for a placeholder that is not closed', () => {
  it('says so', () => {
    expect(mailTemplateErrors(editable({ template: '<p>${bie_name</p>' })).template).toContain('not closed');
  });
});

describe('isMailTemplateChanged', () => {
  it('is true for each part that differs from what is stored', () => {
    expect(isMailTemplateChanged(editable())).toBe(false);
    expect(isMailTemplateChanged(editable({ subject: 'Other' }))).toBe(true);
    expect(isMailTemplateChanged(editable({ contentType: 'text/plain' }))).toBe(true);
    expect(isMailTemplateChanged(editable({ template: 'x ${bie_name}' }))).toBe(true);
  });
});
