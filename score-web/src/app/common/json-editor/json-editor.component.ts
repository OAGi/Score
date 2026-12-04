import {
  AfterViewInit,
  ChangeDetectionStrategy,
  ChangeDetectorRef,
  Component,
  ElementRef,
  forwardRef,
  inject,
  input,
  OnDestroy,
  viewChild
} from '@angular/core';
import { ControlValueAccessor, NG_VALUE_ACCESSOR } from '@angular/forms';
import { MatIconButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';
import { MatTooltip } from '@angular/material/tooltip';
import { MatIconButtonSizesModule } from 'mat-icon-button-sizes';
import type { EditorView } from '@codemirror/view';
import { formatJson, JsonFormatResult, minifyJson } from './json-format';

/**
 * An editor of JSON text, for a form: it works with `ngModel` and reactive forms, the value being the text.
 * It colors the JSON, closes brackets and quotes, indents, tells a mistake where it is (under the text and in the
 * gutter), and formats the text (Shift+Alt+F) or puts it on one line.
 *
 * ```html
 * <score-json-editor label="Schema (JSON)" [(ngModel)]="schemaText" [minLines]="6"/>
 * ```
 *
 * It does not decide what a valid value is: a blank text, or a JSON of another kind than the field takes, is for the form
 * to tell. The editor only tells whether the text is JSON.
 */
@Component({
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatIconButton, MatIconButtonSizesModule, MatIcon, MatTooltip],
  providers: [{ provide: NG_VALUE_ACCESSOR, useExisting: forwardRef(() => JsonEditorComponent), multi: true }],
  selector: 'score-json-editor',
  styleUrl: './json-editor.component.css',
  templateUrl: './json-editor.component.html'
})
export class JsonEditorComponent implements ControlValueAccessor, AfterViewInit, OnDestroy {
  private cdr = inject(ChangeDetectorRef);

  readonly label = input<string>('');
  readonly placeholder = input<string>('');
  /** The lines the editor has at least, and the lines it grows to before it scrolls. */
  readonly minLines = input(4);
  readonly maxLines = input(16);
  readonly lineNumbers = input(true);

  private readonly host = viewChild.required<ElementRef<HTMLElement>>('host');

  private view?: EditorView;
  private codemirror?: typeof import('./json-editor-codemirror');
  private destroyed = false;
  /** CodeMirror is loaded when the editor is first shown: this is settled when the editor is made. */
  ready: Promise<void> = Promise.resolve();
  /** The form is writing a value: the editor shows it, and does not tell the form that it was changed. */
  private writing = false;
  private value = '';
  disabled = false;
  focused = false;
  /** What the editor says about the text: that it is JSON, or where it is not. */
  status?: { text: string; error: boolean };

  private onChange: (value: string) => void = () => {
  };
  private onTouched: () => void = () => {
  };

  ngAfterViewInit(): void {
    this.ready = import('./json-editor-codemirror').then(codemirror => {
      if (this.destroyed) {
        return;
      }
      this.codemirror = codemirror;
      this.view = codemirror.createJsonEditorView({
        parent: this.host().nativeElement,
        doc: this.value,
        disabled: this.disabled,
        placeholder: this.placeholder(),
        lineNumbers: this.lineNumbers(),
        minLines: this.minLines(),
        maxLines: this.maxLines(),
        format: () => this.format(),
        docChanged: text => {
          this.value = text;
          if (!this.writing) {
            this.onChange(this.value);
          }
          this.refreshStatus();
        },
        focusChanged: focused => {
          this.focused = focused;
          if (!focused) {
            this.onTouched();
          }
          this.cdr.markForCheck();
        }
      });
      this.refreshStatus();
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

  private replaceText(text: string) {
    if (!this.view || text === this.text) {
      return;
    }
    this.view.dispatch({ changes: { from: 0, to: this.view.state.doc.length, insert: text } });
  }

  /** Indent the text, if it is JSON; if it is not, say why and leave it as it is. */
  format(): void {
    this.apply(formatJson(this.text));
  }

  /** Put the text on one line, if it is JSON. */
  minify(): void {
    this.apply(minifyJson(this.text));
  }

  private apply(result: JsonFormatResult) {
    if (result.error !== undefined) {
      this.status = { text: result.error, error: true };
      this.cdr.markForCheck();
      return;
    }
    this.replaceText(result.text ?? '');
    this.refreshStatus();
  }

  private refreshStatus() {
    const text = this.text;
    if (!text.trim()) {
      this.status = undefined;
    } else {
      try {
        JSON.parse(text);
        this.status = { text: 'Valid JSON', error: false };
      } catch (e) {
        this.status = { text: (e as Error).message, error: true };
      }
    }
    this.cdr.markForCheck();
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
    this.refreshStatus();
  }

  registerOnChange(fn: (value: string) => void): void {
    this.onChange = fn;
  }

  registerOnTouched(fn: () => void): void {
    this.onTouched = fn;
  }

  setDisabledState(disabled: boolean): void {
    this.disabled = disabled;
    if (this.view && this.codemirror) {
      this.codemirror.setJsonEditorDisabled(this.view, disabled);
    }
    this.cdr.markForCheck();
  }
}
