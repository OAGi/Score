import { Component, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { interval, merge, Subject, switchMap, takeUntil } from 'rxjs';
import { ModuleService } from '../../../domain/module.service';
import { ModuleSetReleaseValidateResponse } from '../../../domain/module';
import { Clipboard } from '@angular/cdk/clipboard';
import { MatSnackBar } from '@angular/material/snack-bar';
import { HttpErrorResponse } from '@angular/common/http';
import { DialogPageComponent } from '../../../../common/dialog-page/dialog-page.component';
import { MatProgressBar } from '@angular/material/progress-bar';
import { MatCard, MatCardContent } from '@angular/material/card';
import { MatButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DialogPageComponent, MatProgressBar, MatCard, MatCardContent, MatButton, MatIcon],
  selector: 'score-module-set-release-validation-dialog',
  styleUrl: './module-set-release-validation-dialog.component.css',
  templateUrl: './module-set-release-validation-dialog.component.html'
})
export class ModuleSetReleaseValidationDialogComponent implements OnInit {
  dialogRef = inject<MatDialogRef<ModuleSetReleaseValidationDialogComponent>>(MatDialogRef);
  moduleService = inject(ModuleService);
  clipboard = inject(Clipboard);
  snackBar = inject(MatSnackBar);
  data = inject(MAT_DIALOG_DATA);

  determinate: boolean;
  resp: ModuleSetReleaseValidateResponse;

  constructor() {

    this.determinate = false;
    this.resp = new ModuleSetReleaseValidateResponse();
    this.resp.progress = 0;
    this.resp.length = 0;
    this.resp.results = new Map<string, string>();
  }

  ngOnInit(): void {
    this.moduleService.validate(
      this.data.moduleSetReleaseId,
      this.data.expressionOption ?? 'XML',
      this.data.expressionVersion
    ).subscribe(resp => {
      const closeTimer$ = new Subject<any>();
      interval(2000).pipe(
        switchMap(() => this.moduleService.progressValidation(this.data.moduleSetReleaseId, resp.requestId)),
        takeUntil(merge(closeTimer$, this.dialogRef.afterClosed())),
      ).subscribe({
        next: (res) => {
          this.resp = res;
          this.resp.results = new Map(Object.entries(res.results ?? {}));
          this.determinate = true;
          if (res.done) {
            closeTimer$.next('Done');
          }
        },
        error: (res: HttpErrorResponse) => {
          this.resp.done = true;
          this.resp.results.set(resp.requestId, res.message);
        }
      });
    });
  }

  get progress(): number {
    if (!this.resp || this.resp.progress === 0 || this.resp.length === 0) {
      return 0;
    }
    return Math.round((this.resp.progress / this.resp.length) * 100);
  }

  get keys(): string[] {
    if (!this.resp.results) {
      return [];
    }

    return Array.from(this.resp.results.keys());
  }

  get invalidKeys(): string[] {
    return this.keys.filter(e => this.value(e) !== 'Valid');
  }

  get validKeys(): string[] {
    return this.keys.filter(e => this.value(e) === 'Valid');
  }

  value(key: string): string {
    return this.resp.results.get(key) ?? '';
  }

  copyToClipboard() {
    this.clipboard.copy(
      '# Invalid: ' + this.invalidKeys.length + '\n' +
      this.invalidKeys.map(e => '- ' + e + ': ' + this.value(e)).join('\n') +
      '\n# Valid: ' + this.validKeys.length + '\n' +
      this.validKeys.map(e => '- ' + e + ': ' + this.value(e)).join('\n')
    );
    this.snackBar.open('Copied to clipboard', '', {
      duration: 3000,
    });
  }

  onNoClick(): void {
    this.dialogRef.close();
  }

  get schemaTypeLabel(): string {
    return this.data.expressionOption === 'JSON' ? 'JSON Schema' : 'XML Schema';
  }

}
