import { Compartment, EditorState, Extension } from '@codemirror/state';
import { EditorView, keymap, lineNumbers } from '@codemirror/view';
import { defaultKeymap, history, historyKeymap, indentLess, insertTab } from '@codemirror/commands';
import { bracketMatching, defaultHighlightStyle, syntaxHighlighting, syntaxTree } from '@codemirror/language';
import { html } from '@codemirror/lang-html';
import { Diagnostic, diagnosticCount, forceLinting, linter, lintGutter } from '@codemirror/lint';
import { placeholderProblems } from '../domain/mail-template';

/**
 * The part of the mail template editor that is made of CodeMirror. Nothing else imports this file but through `import()`,
 * so that CodeMirror is loaded when an editor is first shown, and not with the screens that have one.
 */

/** The language is changed with the content type, after the editor was made: what holds it is a compartment. */
const language = new Compartment();

/** What the linter needs to know, which changes after the editor was made. */
export interface MailTemplateEditorState {
  /** The placeholders that the mail fills. */
  placeholders: string[];
  html: boolean;
}

export interface MailTemplateEditorOptions {
  parent: HTMLElement;
  doc: string;
  state: MailTemplateEditorState;
  /** The text was changed, by the user or by the form. */
  docChanged: (text: string) => void;
  /** The number of problems in the text changed. */
  problemsChanged: (count: number) => void;
}

/** The nodes of the HTML syntax tree that stand for a tag that is not closed, or a closing tag that was not opened. */
const HTML_PROBLEM_NODES = new Set(['MissingCloseTag', 'MismatchedCloseTag', 'IncompleteCloseTag', 'IncompleteTag']);

function languageExtension(isHtml: boolean): Extension {
  return isHtml ? html() : [];
}

function mailLinter(editorState: MailTemplateEditorState) {
  return linter(view => {
    const text = view.state.doc.toString();
    const diagnostics: Diagnostic[] = placeholderProblems(text, editorState.placeholders).map(problem => ({
      from: problem.from,
      to: problem.to,
      severity: 'error',
      message: problem.message
    }));
    if (editorState.html) {
      syntaxTree(view.state).iterate({
        enter: node => {
          if (node.type.isError || HTML_PROBLEM_NODES.has(node.name)) {
            diagnostics.push({
              from: node.from,
              to: Math.max(node.to, Math.min(node.from + 1, view.state.doc.length)),
              severity: 'warning',
              message: 'Check the HTML here: a tag is not closed, or a closing tag has no opening tag.'
            });
          }
        }
      });
    }
    return diagnostics;
  }, { delay: 300 });
}

export function createMailTemplateEditorView(options: MailTemplateEditorOptions): EditorView {
  let problems = -1;
  const extensions: Extension[] = [
    language.of(languageExtension(options.state.html)),
    history(),
    bracketMatching(),
    syntaxHighlighting(defaultHighlightStyle),
    mailLinter(options.state),
    lintGutter(),
    lineNumbers(),
    EditorView.lineWrapping,
    EditorState.tabSize.of(2),
    EditorView.theme({
      '&': { fontSize: '12px', height: '100%' },
      '.cm-content': { fontFamily: 'ui-monospace, SFMono-Regular, Menlo, Consolas, monospace' },
      '.cm-scroller': { overflow: 'auto', lineHeight: '18px' }
    }),
    keymap.of([
      // Tab is a tab character of the text, as in an editor of code; Ctrl-m (Alt-Shift-m on macOS), or Esc and then Tab,
      // leaves the editor for the next control
      { key: 'Tab', run: insertTab, shift: indentLess },
      ...defaultKeymap,
      ...historyKeymap
    ]),
    EditorView.updateListener.of(update => {
      if (update.docChanged) {
        options.docChanged(update.state.doc.toString());
      }
      // The linter answers after the text was changed, with a transaction of its own.
      const count = diagnosticCount(update.state);
      if (count !== problems) {
        problems = count;
        options.problemsChanged(count);
      }
    })
  ];
  return new EditorView({ parent: options.parent, state: EditorState.create({ doc: options.doc, extensions }) });
}

/** The content type changed: the HTML is colored and checked, or it is not. */
export function setMailTemplateEditorHtml(view: EditorView, state: MailTemplateEditorState): void {
  view.dispatch({ effects: language.reconfigure(languageExtension(state.html)) });
  forceLinting(view);
}

/** What the mail fills changed: the text is checked again. */
export function recheckMailTemplateEditor(view: EditorView): void {
  forceLinting(view);
}
