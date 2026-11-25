import { Component, inject, ChangeDetectionStrategy } from '@angular/core';
import {Clipboard} from '@angular/cdk/clipboard';
import {MAT_SNACK_BAR_DATA, MatSnackBarRef, MatSnackBarLabel, MatSnackBarActions, MatSnackBarAction} from '@angular/material/snack-bar';
import {MatIcon} from '@angular/material/icon';
import {MatDivider} from '@angular/material/divider';
import {MatButton} from '@angular/material/button';

@Component({
    selector: 'score-multi-actions-snack-bar',
    templateUrl: './multi-actions-snack-bar.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    styleUrls: ['./multi-actions-snack-bar.component.css'],
    imports: [MatIcon, MatDivider, MatSnackBarLabel, MatSnackBarActions, MatButton, MatSnackBarAction]
})
export class MultiActionsSnackBarComponent {
  private clipboard = inject(Clipboard);
  data = inject(MAT_SNACK_BAR_DATA);

  snackBarRef = inject(MatSnackBarRef);

}
