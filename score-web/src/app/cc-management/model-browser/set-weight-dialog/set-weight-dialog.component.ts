import {Component, inject, ChangeDetectionStrategy} from '@angular/core';
import {CommonModule} from '@angular/common';
import {FormsModule} from '@angular/forms';
import {A11yModule} from '@angular/cdk/a11y';
import {MAT_DIALOG_DATA, MatDialogModule, MatDialogRef} from '@angular/material/dialog';
import {MatButtonModule} from '@angular/material/button';
import {MatIconModule} from '@angular/material/icon';

export interface SetWeightDialogData {
  /** Display name (property term) of the sibling being reordered. */
  name: string;
  /** The current order weight, if this sibling already has one. */
  currentWeight?: number;
}

/**
 * Prompts for the integer ORDER WEIGHT of a sibling (Issue #1638).
 *
 * Result contract (via {@code MatDialogRef.close}):
 * <ul>
 *   <li>a {@code number} — set this weight;</li>
 *   <li>{@code null} — reset this sibling to its default (seq_key) position;</li>
 *   <li>{@code undefined} — cancel (no change).</li>
 * </ul>
 */
@Component({
  standalone: true,
  selector: 'score-set-weight-dialog',
  imports: [CommonModule, FormsModule, A11yModule, MatDialogModule, MatButtonModule, MatIconModule],
  templateUrl: './set-weight-dialog.component.html',
  changeDetection: ChangeDetectionStrategy.Eager,
  styleUrl: './set-weight-dialog.component.css',
})
export class SetWeightDialogComponent {
  dialogRef = inject<MatDialogRef<SetWeightDialogComponent>>(MatDialogRef);
  data = inject<SetWeightDialogData>(MAT_DIALOG_DATA);
  weight: number | null = (this.data.currentWeight !== undefined && this.data.currentWeight !== null)
    ? this.data.currentWeight : null;

  get hasCurrent(): boolean {
    return this.data.currentWeight !== undefined && this.data.currentWeight !== null;
  }

  isValid(): boolean {
    return this.weight !== null && this.weight !== undefined && !isNaN(Number(this.weight));
  }

  save(): void {
    if (!this.isValid()) {
      return;
    }
    this.dialogRef.close(Math.trunc(Number(this.weight)));
  }

  reset(): void {
    this.dialogRef.close(null);
  }

  cancel(): void {
    this.dialogRef.close(undefined);
  }
}
