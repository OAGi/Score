import { Component, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef, MatDialogClose } from '@angular/material/dialog';
import { ContextSchemeValue } from '../domain/context-scheme';
import { DialogPageComponent } from '../../../common/dialog-page/dialog-page.component';
import { MatCard, MatCardContent } from '@angular/material/card';
import { MatFormField, MatLabel } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { FormsModule } from '@angular/forms';
import { MatButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DialogPageComponent, MatCard, MatCardContent, MatFormField, MatLabel, MatInput, FormsModule, MatButton, MatDialogClose, MatIcon],
  selector: 'score-context-scheme-value-dialog',
  styleUrl: './context-scheme-value-dialog.component.css',
  templateUrl: './context-scheme-value-dialog.component.html'
})
export class ContextSchemeValueDialogComponent implements OnInit {
  dialogRef = inject<MatDialogRef<ContextSchemeValueDialogComponent>>(MatDialogRef);
  contextSchemeValue = inject<ContextSchemeValue>(MAT_DIALOG_DATA);

  isAddAction;
  actionName;

  onNoClick(): void {
    this.dialogRef.close();
  }

  ngOnInit() {
    this.isAddAction = (this.contextSchemeValue.guid === undefined);
    if (this.isAddAction) {
      this.actionName = 'Add';
    } else {
      this.actionName = 'Edit';
    }
  }

  isDisabled() {
    return !this.contextSchemeValue.value?.trim();
  }
}
