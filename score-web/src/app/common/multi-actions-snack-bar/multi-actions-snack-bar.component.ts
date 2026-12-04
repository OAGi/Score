import { Component, inject, ChangeDetectionStrategy } from '@angular/core';
import { Clipboard } from '@angular/cdk/clipboard';
import { MAT_SNACK_BAR_DATA, MatSnackBarRef, MatSnackBarLabel, MatSnackBarActions, MatSnackBarAction } from '@angular/material/snack-bar';
import { MatIcon } from '@angular/material/icon';
import { MatDivider } from '@angular/material/divider';
import { MatButton } from '@angular/material/button';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [MatIcon, MatDivider, MatSnackBarLabel, MatSnackBarActions, MatButton, MatSnackBarAction],
  selector: 'score-multi-actions-snack-bar',
  styleUrl: './multi-actions-snack-bar.component.css',
  templateUrl: './multi-actions-snack-bar.component.html'
})
export class MultiActionsSnackBarComponent {
  private clipboard = inject(Clipboard);
  data = inject(MAT_SNACK_BAR_DATA);

  snackBarRef = inject(MatSnackBarRef);

}
