import { Component, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import {MAT_DIALOG_DATA, MatDialogRef, MatDialogTitle, MatDialogContent, MatDialogActions, MatDialogClose} from '@angular/material/dialog';
import {ConfirmDialogConfig} from './confirm-dialog.domain';
import {MatIconButton, MatButton} from '@angular/material/button';
import {MatIconButtonSizesModule} from 'mat-icon-button-sizes';
import {MatIcon} from '@angular/material/icon';
import {CdkScrollable} from '@angular/cdk/scrolling';

@Component({
    selector: 'score-confirm-dialog',
    templateUrl: './confirm-dialog.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    styleUrls: ['./confirm-dialog.component.css'],
    imports: [MatDialogTitle, MatIconButton, MatIconButtonSizesModule, MatIcon, CdkScrollable, MatDialogContent, MatDialogActions, MatButton, MatDialogClose]
})
export class ConfirmDialogComponent implements OnInit {
  dialogRef = inject<MatDialogRef<ConfirmDialogComponent>>(MatDialogRef);
  config = inject<ConfirmDialogConfig>(MAT_DIALOG_DATA);

  ngOnInit(): void {
  }

  onNoClick(): void {
    this.dialogRef.close();
  }

}
