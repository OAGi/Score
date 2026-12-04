import { ChangeDetectionStrategy, Component, HostListener, OnDestroy, OnInit, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DomSanitizer, SafeHtml } from '@angular/platform-browser';
import { MatButton } from '@angular/material/button';
import { MatCard, MatCardContent } from '@angular/material/card';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTabLink, MatTabNav, MatTabNavPanel } from '@angular/material/tabs';
import { MatToolbar } from '@angular/material/toolbar';
import { EMPTY, Subject } from 'rxjs';
import { catchError, debounceTime, map, switchMap, takeUntil } from 'rxjs/operators';
import { BasePageComponent } from '../../common/base-page/base-page.component';
import { ColumnSelectorComponent } from '../../common/column-selector/column-selector.component';
import { SettingsMenuComponent } from '../settings-menu/settings-menu.component';
import {
  EditableMailTemplate,
  isMailTemplateChanged,
  MailTemplateInfo,
  mailTemplateErrors
} from './domain/mail-template';
import { SettingsMailTemplatesService } from './domain/settings-mail-templates.service';
import { MailTemplateEditorComponent } from './mail-template-editor/mail-template-editor.component';

/**
 * The mails that the application sends: an administrator edits the subject and the content of each, and sees the content
 * the way the recipient gets it, with sample values in the placeholders. The server fills the placeholders, so only the
 * ones it fills can be used.
 */
@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [BasePageComponent, SettingsMenuComponent, MatCard, MatCardContent, MatToolbar, ColumnSelectorComponent,
    MatButton, FormsModule, MailTemplateEditorComponent, MatTabNav, MatTabLink, MatTabNavPanel],
  selector: 'score-settings-mail-templates',
  styleUrl: './settings-mail-templates.component.css',
  templateUrl: './settings-mail-templates.component.html'
})
export class SettingsMailTemplatesComponent implements OnInit, OnDestroy {
  private service = inject(SettingsMailTemplatesService);
  private sanitizer = inject(DomSanitizer);
  private snackBar = inject(MatSnackBar);

  /** The names of the placeholders of each mail, made once: the editor checks the content again when this is a new array. */
  private readonly placeholderNameCache = new Map<string, string[]>();

  loading = false;
  /** On a wide screen the preview is next to the content, and can be folded away. */
  previewOpen = true;
  /** On a narrow screen the content and the preview take turns: this is the one that is shown. */
  pane: 'content' | 'preview' = 'content';
  /** How many mistakes the content of the template on the page has, which the editor tells. */
  problems = 0;
  templates: EditableMailTemplate[] = [];
  /** The template on the page, which the selector in the title chooses. */
  selected: EditableMailTemplate | undefined;
  /** What the selector lists. It is made again when a template changes, not on every check, as the selector starts over with a new list. */
  choices: { name: string; selected: boolean }[] = [];

  /** The previews as HTML for the frame, made once per answer: a new value on every check would reload the frame. */
  private previewHtml = new Map<string, SafeHtml>();
  private readonly previewRequests$ = new Subject<EditableMailTemplate>();
  private readonly destroy$ = new Subject<void>();

  ngOnInit() {
    // One request at a time: what is typed in a tab is the only thing that changes while the answer is awaited.
    this.previewRequests$.pipe(
      debounceTime(300),
      switchMap(t => this.service.preview(t.saved.name, t.contentType, t.template).pipe(
        map(content => ({ t, content })),
        catchError(() => EMPTY))),
      takeUntil(this.destroy$)
    ).subscribe(({ t, content }) => this.showPreview(t, content));

    this.loading = true;
    this.service.load().subscribe({
      next: infos => {
        this.templates = infos.map(info => this.toEditable(info));
        this.templates.forEach(t => this.loadPreview(t));
        this.selected = this.templates[0];
        this.refreshChoices();
        this.loading = false;
      },
      error: () => {
        this.loading = false;
      }
    });
  }

  ngOnDestroy() {
    this.destroy$.next();
    this.destroy$.complete();
  }

  private toEditable(info: MailTemplateInfo): EditableMailTemplate {
    return { saved: info, subject: info.subject, contentType: info.contentType, template: info.template, preview: '' };
  }

  private loadPreview(t: EditableMailTemplate) {
    this.service.preview(t.saved.name, t.contentType, t.template).subscribe({
      next: content => this.showPreview(t, content),
      error: () => {
      }
    });
  }

  private showPreview(t: EditableMailTemplate, content: string) {
    t.preview = content;
    this.previewHtml.set(t.saved.name, this.sanitizer.bypassSecurityTrustHtml(content));
  }

  /**
   * The frame runs no script, whatever the content is (the sandbox does not allow scripts), and its links go nowhere.
   * It is the same origin because a frame of its own origin is laid out wrongly in the narrow box of the page.
   */
  htmlPreview(t: EditableMailTemplate): SafeHtml | undefined {
    return this.previewHtml.get(t.saved.name);
  }

  /** Asks for a new preview once the typing pauses. */
  changed(t: EditableMailTemplate) {
    this.previewRequests$.next(t);
    this.refreshChoices();
  }

  /** A template that has changes that are not saved yet ends with an asterisk. */
  private label(t: EditableMailTemplate): string {
    return isMailTemplateChanged(t) ? t.saved.title + ' *' : t.saved.title;
  }

  get selectedTitle(): string {
    return this.selected ? this.label(this.selected) : '-';
  }

  private refreshChoices() {
    this.choices = this.templates.map(t => ({ name: this.label(t), selected: t === this.selected }));
  }

  onTemplateChange(columns: { name: string; selected: boolean }[]) {
    const name = columns.find(c => c.selected)?.name;
    this.selected = this.templates.find(t => this.label(t) === name) ?? this.selected;
    this.refreshChoices();
  }

  errors(t: EditableMailTemplate) {
    return mailTemplateErrors(t);
  }

  isChanged(t: EditableMailTemplate): boolean {
    return isMailTemplateChanged(t);
  }

  canSave(t: EditableMailTemplate): boolean {
    return isMailTemplateChanged(t) && Object.keys(mailTemplateErrors(t)).length === 0;
  }

  /** The template on the page, as a list of one: the editor is made again for each mail. */
  get selectedList(): EditableMailTemplate[] {
    return this.selected ? [this.selected] : [];
  }

  placeholderNames(t: EditableMailTemplate): string[] {
    let names = this.placeholderNameCache.get(t.saved.name);
    if (!names) {
      names = t.saved.placeholders.map(p => p.name);
      this.placeholderNameCache.set(t.saved.name, names);
    }
    return names;
  }

  /** Puts ${name} where the caret is in the content; the editor tells the page that the content changed. */
  insertPlaceholder(_t: EditableMailTemplate, name: string, editor: MailTemplateEditorComponent) {
    editor.insert('${' + name + '}');
  }

  save(t: EditableMailTemplate) {
    if (!this.canSave(t)) {
      return;
    }
    t.subject = t.subject.trim();
    this.service.update(t.saved.name, t.subject, t.contentType, t.template).subscribe(() => {
      t.saved = { ...t.saved, subject: t.subject, contentType: t.contentType, template: t.template };
      this.refreshChoices();
      this.snackBar.open('Updated', '', { duration: 3000 });
    });
  }

  revert(t: EditableMailTemplate) {
    t.subject = t.saved.subject;
    t.contentType = t.saved.contentType;
    t.template = t.saved.template;
    this.changed(t);
  }

  @HostListener('document:keydown', ['$event'])
  handleKeyboardEvent($event: KeyboardEvent) {
    // Handle 'Ctrl/Command+S'
    if (($event.metaKey || $event.ctrlKey) && $event.key?.toLowerCase() === 's') {
      const t = this.selected;
      if (!t) {
        return;
      }
      $event.preventDefault();
      $event.stopPropagation();
      this.save(t);
    }
  }
}
