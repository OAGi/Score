import { Component, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef, MatDialogClose } from '@angular/material/dialog';
import { CodeListValue } from '../domain/code-list';
import { hashCode } from '../../common/utility';
import { DialogPageComponent } from '../../common/dialog-page/dialog-page.component';
import { MatCard, MatCardContent } from '@angular/material/card';
import { MatFormField, MatLabel } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { FormsModule } from '@angular/forms';
import { MatCheckbox } from '@angular/material/checkbox';
import { MatButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DialogPageComponent, MatCard, MatCardContent, MatFormField, MatLabel, MatInput, FormsModule, MatCheckbox, MatButton, MatDialogClose, MatIcon],
  selector: 'score-code-list-value-dialog',
  styleUrl: './code-list-value-dialog.component.css',
  templateUrl: './code-list-value-dialog.component.html'
})
export class CodeListValueDialogComponent implements OnInit {
  dialogRef = inject<MatDialogRef<CodeListValueDialogComponent>>(MatDialogRef);
  data = inject(MAT_DIALOG_DATA);

  _hashCode;
  isAddAction;
  actionName;
  codeListValue: CodeListValue;
  lastRevisionValue: CodeListValue;
  isEditable = false;

  constructor() {
    const data = this.data;

    this.codeListValue = data.codeListValue;
    this.lastRevisionValue = data.lastRevisionValue;
    this.isEditable = data.isEditable;

    this._hashCode = hashCode(this.codeListValue);
  }

  get hasRevision(): boolean {
    return this.lastRevisionValue !== undefined;
  }

  get derived(): boolean {
    return !!this.codeListValue.basedCodeListValueManifestId;
  }

  get wasDeprecated(): boolean {
    return (!!this.lastRevisionValue && this.lastRevisionValue.deprecated);
  }

  get isDeprecatedChangeable(): boolean {
    if (this.hasRevision && !this.wasDeprecated) {
      return true;
    }
    return false;
  }

  onNoClick(): void {
    this.dialogRef.close();
  }

  ngOnInit() {
    if (!this.isEditable) {
      this.actionName = 'View';
      return;
    }

    this.isAddAction = (this.codeListValue.guid === undefined);
    if (this.isAddAction) {
      this.actionName = 'Add';
    } else {
      this.actionName = 'Edit';
    }
  }

  isDisabled() {
    return (this.codeListValue.value === undefined || this.codeListValue.value === null || this.codeListValue.value.trim() === '') ||
      (this.codeListValue.meaning === undefined || this.codeListValue.meaning === null || this.codeListValue.meaning.trim() === '') ||
      !this.isDirty();
  }

  color(codeListValue: CodeListValue): string {
    return 'blue';
  }

  isDisabledColor(codeListValue: CodeListValue) {
    return this.color(codeListValue) !== 'green';
  }

  isAvailable(codeListValue: CodeListValue): boolean {
    return this.color(codeListValue) !== 'bright-red' || this.color(codeListValue) !== 'dull-red';
  }

  isDirty(): boolean {
    return this._hashCode !== hashCode(this.codeListValue);
  }

}
