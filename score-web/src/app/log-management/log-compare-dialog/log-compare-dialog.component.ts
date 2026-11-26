import { Component, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import {MAT_DIALOG_DATA, MatDialog, MatDialogRef, MatDialogContent} from '@angular/material/dialog';
import {OagisComponentTypes} from '../../cc-management/domain/core-component-node';
import {LogChangeSummaryDialogComponent} from '../log-change-summary-dialog/log-change-summary-dialog.component';
import {
  AccSnapshot,
  AsccpSnapshot,
  AssociationSnapshot,
  BccpSnapshot,
  CcSnapshot,
  DtScSnapshot,
  DtSnapshot,
  SnapshotPair
} from '../domain/log';
import {LogService} from '../domain/log.service';
import {forkJoin} from 'rxjs';
import {MatIconButton} from '@angular/material/button';
import {MatTooltip} from '@angular/material/tooltip';
import {MatIcon} from '@angular/material/icon';
import {CdkScrollable} from '@angular/cdk/scrolling';
import {MatCard, MatCardTitle, MatCardContent} from '@angular/material/card';
import {MatFormField, MatLabel} from '@angular/material/form-field';
import {MatInput} from '@angular/material/input';
import {MatCheckbox} from '@angular/material/checkbox';
import { UpperCasePipe } from '@angular/common';
import { UnboundedPipe } from '../../common/utility';

@Component({
    selector: 'score-log-compare-dialog',
    templateUrl: './log-compare-dialog.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    styleUrls: ['./log-compare-dialog.component.css'],
    imports: [
        MatIconButton,
        MatTooltip,
        MatIcon,
        CdkScrollable,
        MatDialogContent,
        MatCard,
        MatCardTitle,
        MatCardContent,
        MatFormField,
        MatLabel,
        MatInput,
        MatCheckbox,
        UpperCasePipe,
        UnboundedPipe,
    ],
})
export class LogCompareDialogComponent implements OnInit {
  private service = inject(LogService);
  private dialog = inject(MatDialog);
  dialogRef = inject<MatDialogRef<LogCompareDialogComponent>>(MatDialogRef);
  data = inject(MAT_DIALOG_DATA);

  componentTypes = OagisComponentTypes;
  pair: SnapshotPair;

  /** Opens the change summary of the two compared log entries (issue #1533). */
  openChangeSummary() {
    this.dialog.open(LogChangeSummaryDialogComponent, {
      data: {
        before: this.data.before,
        after: this.data.after
      },
      width: '720px',
      maxWidth: '90vw'
    });
  }

  ngOnInit() {
    forkJoin([
      this.service.getSnapshot(this.data.before),
      this.service.getSnapshot(this.data.after)
    ]).subscribe(([before, after]) => {
      this.pair = new SnapshotPair(before, after);
      if (this.pair.component.toUpperCase() === 'ACC') {
        this.setAssociationColor(this.asAcc(this.pair.before), this.asAcc(this.pair.after));
      } else if (this.pair.component.toUpperCase() === 'DT') {
        this.setDtScColor(this.asDt(this.pair.before), this.asDt(this.pair.after));
      }
    });
  }

  get component(): string {
    return (this.pair) ? this.pair.component.toUpperCase() : '';
  }

  get before(): CcSnapshot {
    return this.pair ? this.pair.before : undefined;
  }

  get after(): CcSnapshot {
    return this.pair ? this.pair.after : undefined;
  }

  get associations(): SnapshotPair[] {
    return this.pair ? this.pair.associations : [];
  }

  asAcc(snapshot: CcSnapshot): AccSnapshot {
    return snapshot as AccSnapshot;
  }

  asAssociation(snapshot: CcSnapshot): AssociationSnapshot {
    return snapshot as unknown as AssociationSnapshot;
  }

  asAsccp(snapshot: CcSnapshot): AsccpSnapshot {
    return snapshot as AsccpSnapshot;
  }

  asBccp(snapshot: CcSnapshot): BccpSnapshot {
    return snapshot as BccpSnapshot;
  }

  asDt(snapshot: CcSnapshot): DtSnapshot {
    return snapshot as DtSnapshot;
  }

  asDtSc(snapshot: CcSnapshot): DtScSnapshot {
    return snapshot as unknown as DtScSnapshot;
  }

  close() {
    this.dialogRef.close();
  }

  isBoolean(obj: any) {
    if (obj === null || obj === undefined) {
      return false;
    }
    return obj.toString() === 'true' || obj.toString() === 'false' || obj.toString() === '0';
  }

  diffClass(before: any, after: any) {
    if (before === after) {
      return '';
    }
    if (before === undefined || before === ' ') {
      return 'Added';
    }
    if (after === undefined || after === ' ') {
      return 'Deleted';
    }
    return 'Modified';
  }

  diffClassForAssociation(beforeAssociation: AssociationSnapshot,
                          afterAssociation: AssociationSnapshot,
                          idx: number) {
    if (beforeAssociation.guid !== afterAssociation.guid) {
      return 'Modified';
    }
    return '';
  }

  setAssociationColor(before: AccSnapshot, after: AccSnapshot) {
    this.markChanges(before.associations, after.associations,
      (a, b) => JSON.stringify(a) !== JSON.stringify(b));
  }

  /** Marks the supplementary components that were added, deleted or modified, as the associations of an ACC are. */
  setDtScColor(before: DtSnapshot, after: DtSnapshot) {
    // The index is the position in the list, and the color is this mark: neither is a change of the component.
    const content = (sc: DtScSnapshot) => JSON.stringify({...sc, index: undefined, color: undefined});
    this.markChanges(before.dtScList, after.dtScList, (a, b) => content(a) !== content(b));
  }

  private markChanges<T extends { guid: string; color: string }>(
    beforeList: T[], afterList: T[], differs: (a: T, b: T) => boolean) {
    for (const a of afterList) {
      const b = beforeList.find(candidate => candidate.guid === a.guid);
      if (!b) {
        a.color = 'Added';
      } else if (differs(a, b)) {
        a.color = 'Modified';
        b.color = 'Modified';
      }
    }
    for (const b of beforeList) {
      if (!afterList.some(a => a.guid === b.guid)) {
        b.color = 'Deleted';
      }
    }
  }
}
