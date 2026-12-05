import {
  AfterViewInit,
  ChangeDetectionStrategy,
  ChangeDetectorRef,
  Component,
  effect,
  ElementRef,
  forwardRef,
  inject,
  input,
  OnDestroy,
  output,
  viewChild
} from '@angular/core';
import { ControlValueAccessor, NG_VALUE_ACCESSOR } from '@angular/forms';
import type { EditorView } from '@codemirror/view';
import type { MailTemplateEditorState } from './mail-template-codemirror';

/**
 * An editor of the content of a mail template, for a form: it works with `ngModel`, the value being the text.
 * It colors the HTML, and tells a mistake where it is (under the text and in the gutter): a placeholder that the mail does not
 * fill, a placeholder that is not closed, and a tag that is not closed.
 *
 * ```html
 * <score-mail-template-editor [(ngModel)]="template" [placeholders]="names" [html]="true"/>
 * ```
 */
@Component({
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [{ provide: NG_VALUE_ACCESSOR, useExisting: forwardRef(() => MailTemplateEditorComponent), multi: true }],
  selector: 'score-mail-template-editor',
  styleUrl: './mail-template-editor.component.css',
  templateUrl: './mail-template-editor.component.html'
})
export class MailTemplateEditorComponent implements ControlValueAccessor, AfterViewInit, OnDestroy {
  private cdr = inject(ChangeDetectorRef);

  /** The names of the placeholders that the mail fills. */
  readonly placeholders = input<string[]>([]);
  /** Whether the content is HTML, which is colored and checked, or plain text. */
  readonly html = input(true);
  /** How many mistakes the text has, which the editor marks; said again when it changes. */
  readonly problemsChange = output<number>();

  private readonly host = viewChild.required<ElementRef<HTMLElement>>('host');

  private view?: EditorView;
  private codemirror?: typeof import('./mail-template-codemirror');
  private destroyed = false;
  private readonly editorState: MailTemplateEditorState = { placeholders: [], html: true };
  /** CodeMirror is loaded when the editor is first shown: this is settled when the editor is made. */
  ready: Promise<void> = Promise.resolve();
  /** The form is writing a value: the editor shows it, and does not tell the form that it was changed. */
  private writing = false;
  private value = '';
  disabled = false;
  problems = 0;

  private onChange: (value: string) => void = () => {
  };
  private onTouched: () => void = () => {
  };

  constructor() {
    // What the mail fills, and the content type, are known after the editor was made and may change: the text is checked again.
    effect(() => {
      this.editorState.placeholders = this.placeholders();
      this.editorState.html = this.html();
      if (this.view && this.codemirror) {
        this.codemirror.setMailTemplateEditorHtml(this.view, this.editorState);
      }
    });
  }

  ngAfterViewInit(): void {
    this.ready = import('./mail-template-codemirror').then(codemirror => {
      if (this.destroyed) {
        return;
      }
      this.codemirror = codemirror;
      this.view = codemirror.createMailTemplateEditorView({
        parent: this.host().nativeElement,
        doc: this.value,
        state: this.editorState,
        docChanged: text => {
          this.value = text;
          if (!this.writing) {
            this.onChange(this.value);
          }
        },
        problemsChanged: count => {
          this.problems = count;
          this.problemsChange.emit(count);
          this.cdr.markForCheck();
        }
      });
    });
  }

  ngOnDestroy(): void {
    this.destroyed = true;
    this.view?.destroy();
  }

  /** The text of the editor. */
  get text(): string {
    return this.view ? this.view.state.doc.toString() : this.value;
  }

  /** Puts the text where the caret is (in place of what is selected), and leaves the caret after it. */
  insert(text: string): void {
    const view = this.view;
    if (!view) {
      return;
    }
    view.dispatch(view.state.replaceSelection(text), { scrollIntoView: true });
    view.focus();
  }

  private replaceText(text: string) {
    if (!this.view || text === this.text) {
      return;
    }
    this.view.dispatch({ changes: { from: 0, to: this.view.state.doc.length, insert: text } });
  }

  // ControlValueAccessor

  writeValue(value: string | null | undefined): void {
    this.value = value ?? '';
    this.writing = true;
    try {
      this.replaceText(this.value);
    } finally {
      this.writing = false;
    }
  }

  registerOnChange(fn: (value: string) => void): void {
    this.onChange = fn;
  }

  registerOnTouched(fn: () => void): void {
    this.onTouched = fn;
  }

  setDisabledState(disabled: boolean): void {
    this.disabled = disabled;
    this.cdr.markForCheck();
  }
}
