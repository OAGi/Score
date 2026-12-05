import { Compartment, EditorState, Extension } from '@codemirror/state';
import { EditorView, keymap, lineNumbers, placeholder } from '@codemirror/view';
import { defaultKeymap, history, historyKeymap, indentLess, insertTab } from '@codemirror/commands';
import { bracketMatching, defaultHighlightStyle, indentOnInput, syntaxHighlighting } from '@codemirror/language';
import { closeBrackets, closeBracketsKeymap } from '@codemirror/autocomplete';
import { json, jsonParseLinter } from '@codemirror/lang-json';
import { linter, lintGutter } from '@codemirror/lint';

/**
 * The part of the JSON editor that is made of CodeMirror. Nothing else imports this file but through `import()`, so that
 * CodeMirror is loaded when an editor is first shown, and not with the screens that have one.
 */

const jsonLint = jsonParseLinter();

/** The editor can be disabled after it was made: what makes it not editable is a compartment. */
const editable = new Compartment();

export interface JsonEditorOptions {
  parent: HTMLElement;
  doc: string;
  disabled: boolean;
  placeholder: string;
  lineNumbers: boolean;
  minLines: number;
  maxLines: number;
  /** Shift+Alt+F. */
  format: () => void;
  /** The text was changed, by the user or by the form. */
  docChanged: (text: string) => void;
  focusChanged: (focused: boolean) => void;
}

function editableExtensions(disabled: boolean): Extension {
  return [EditorView.editable.of(!disabled), EditorState.readOnly.of(disabled)];
}

export function createJsonEditorView(options: JsonEditorOptions): EditorView {
  const lineHeight = 18;
  const extensions: Extension[] = [
    editable.of(editableExtensions(options.disabled)),
    history(),
    indentOnInput(),
    bracketMatching(),
    closeBrackets(),
    syntaxHighlighting(defaultHighlightStyle),
    json(),
    // an empty editor is not a mistake: the form tells whether a value is required
    linter(view => (view.state.doc.toString().trim() ? jsonLint(view) : [])),
    lintGutter(),
    EditorView.lineWrapping,
    EditorState.tabSize.of(2),
    EditorView.theme({
      '.cm-content': { minHeight: options.minLines * lineHeight + 'px' },
      '.cm-scroller': { maxHeight: options.maxLines * lineHeight + 'px', overflow: 'auto', lineHeight: lineHeight + 'px' }
    }),
    keymap.of([
      { key: 'Shift-Alt-f', run: () => (options.format(), true) },
      // Tab is a tab character of the text, as in an editor of code; Ctrl-m (Alt-Shift-m on macOS), or Esc and then Tab,
      // leaves the editor for the next control
      { key: 'Tab', run: insertTab, shift: indentLess },
      ...closeBracketsKeymap,
      ...defaultKeymap,
      ...historyKeymap
    ]),
    EditorView.updateListener.of(update => {
      if (update.docChanged) {
        options.docChanged(update.state.doc.toString());
      }
      if (update.focusChanged) {
        options.focusChanged(update.view.hasFocus);
      }
    })
  ];
  if (options.lineNumbers) {
    extensions.push(lineNumbers());
  }
  if (options.placeholder) {
    extensions.push(placeholder(options.placeholder));
  }
  return new EditorView({ parent: options.parent, state: EditorState.create({ doc: options.doc, extensions }) });
}

export function setJsonEditorDisabled(view: EditorView, disabled: boolean): void {
  view.dispatch({ effects: editable.reconfigure(editableExtensions(disabled)) });
}
