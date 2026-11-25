import { Component, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import {MAT_DIALOG_DATA, MatDialogRef, MatDialogClose} from '@angular/material/dialog';
import {AuthService} from '../../authentication/auth.service';
import { DialogPageComponent } from '../../common/dialog-page/dialog-page.component';
import {MatFormField, MatLabel} from '@angular/material/form-field';
import {MatInput} from '@angular/material/input';
import { FormsModule } from '@angular/forms';
import {MatButton} from '@angular/material/button';
import {MatIcon} from '@angular/material/icon';

@Component({
    selector: 'score-bie-deprecate-dialog',
    templateUrl: './bie-deprecate-dialog.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    styleUrls: ['./bie-deprecate-dialog.component.css'],
    imports: [DialogPageComponent, MatFormField, MatLabel, MatInput, FormsModule, MatButton, MatIcon, MatDialogClose]
})
export class BieDeprecateDialogComponent implements OnInit {
  dialogRef = inject<MatDialogRef<BieDeprecateDialogComponent>>(MatDialogRef);
  private auth = inject(AuthService);
  data = inject(MAT_DIALOG_DATA);

  onNoClick(): void {
    this.dialogRef.close();
  }

  ngOnInit() {
  }

}
