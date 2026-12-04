import { Component, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef, MatDialogClose } from '@angular/material/dialog';
import { AgencyIdListValue } from '../domain/agency-id-list';
import { hashCode } from '../../common/utility';
import { DialogPageComponent } from '../../common/dialog-page/dialog-page.component';
import { MatCard, MatCardContent } from '@angular/material/card';
import { MatFormField, MatLabel } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { FormsModule } from '@angular/forms';
import { MatCheckbox } from '@angular/material/checkbox';
import { MatTooltip } from '@angular/material/tooltip';
import { MatButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DialogPageComponent, MatCard, MatCardContent, MatFormField, MatLabel, MatInput, FormsModule, MatCheckbox, MatTooltip, MatButton, MatDialogClose, MatIcon],
  selector: 'score-agency-id-list-value-dialog',
  styleUrl: './agency-id-list-value-dialog.component.css',
  templateUrl: './agency-id-list-value-dialog.component.html'
})
export class AgencyIdListValueDialogComponent implements OnInit {
  dialogRef = inject<MatDialogRef<AgencyIdListValueDialogComponent>>(MatDialogRef);
  data = inject(MAT_DIALOG_DATA);

  _hashCode;
  userRoles: string[] = [];
  isAddAction;
  actionName;
  agencyIdListValue: AgencyIdListValue;
  lastRevisionValue: AgencyIdListValue;
  agencyId: number;
  isEditable = false;

  constructor() {
    const data = this.data;

    this.agencyIdListValue = new AgencyIdListValue(data.agencyIdListValue);
    this.lastRevisionValue = data.lastRevisionValue;
    this.userRoles = data.userRoles;
    this.agencyId = data.agencyId;
    this.isEditable = data.isEditable;

    this._hashCode = this.agencyIdListValue.hashCode;
  }

  get isDeveloper(): boolean {
    return this.userRoles.includes('developer');
  }

  get hasRevision(): boolean {
    return !!this.lastRevisionValue;
  }

  get derived(): boolean {
    return !!this.agencyIdListValue.basedAgencyIdListValueManifestId;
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

    this.isAddAction = (this.agencyIdListValue.guid === undefined);
    if (this.isAddAction) {
      this.actionName = 'Add';
    } else {
      this.actionName = 'Edit';
    }
  }

  isDisabled() {
    return (this.agencyIdListValue.value === undefined || this.agencyIdListValue.value === null || this.agencyIdListValue.value.trim() === '') ||
      (this.agencyIdListValue.name === undefined || this.agencyIdListValue.name === null || this.agencyIdListValue.name.trim() === '') ||
      !this.isDirty();
  }

  isDirty(): boolean {
    return this._hashCode !== hashCode(this.agencyIdListValue);
  }

}
