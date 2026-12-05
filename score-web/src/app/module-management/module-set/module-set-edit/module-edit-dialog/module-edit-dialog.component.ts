import { Component, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { finalize } from 'rxjs/operators';
import { ConfirmDialogService } from '../../../../common/confirm-dialog/confirm-dialog.service';
import { initFilter, sha256 } from '../../../../common/utility';
import { NamespaceSummary } from '../../../../namespace-management/domain/namespace';
import { NamespaceService } from '../../../../namespace-management/domain/namespace.service';
import { ModuleElement, ModuleSet } from '../../../domain/module';
import { moduleNameError } from '../../../domain/module-name';
import { ModuleService } from '../../../domain/module.service';
import { FormControl, FormsModule, ReactiveFormsModule } from '@angular/forms';
import { ReplaySubject } from 'rxjs';
import { MatProgressSpinner } from '@angular/material/progress-spinner';
import { DialogPageComponent } from '../../../../common/dialog-page/dialog-page.component';
import { MatFormField, MatHint, MatLabel } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { MatSelect } from '@angular/material/select';
import { MatOption } from '@angular/material/autocomplete';
import { MatSelectSearchComponent } from 'ngx-mat-select-search';
import { MatButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';
import { AsyncPipe } from '@angular/common';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [MatProgressSpinner, DialogPageComponent, MatFormField, MatHint, MatLabel, MatInput, FormsModule, MatSelect, MatOption, MatSelectSearchComponent, ReactiveFormsModule, MatButton, MatIcon, AsyncPipe],
  selector: 'score-module-edit-dialog',
  styleUrl: './module-edit-dialog.component.css',
  templateUrl: './module-edit-dialog.component.html'
})
export class ModuleEditDialogComponent implements OnInit {
  dialogRef = inject<MatDialogRef<ModuleEditDialogComponent>>(MatDialogRef);
  private service = inject(ModuleService);
  private snackBar = inject(MatSnackBar);
  private namespaceService = inject(NamespaceService);
  private confirmDialogService = inject(ConfirmDialogService);
  data = inject(MAT_DIALOG_DATA);

  $hashCode: string;

  namespaceList: NamespaceSummary[];

  namespaceListFilterCtrl: FormControl = new FormControl();
  filteredNamespaceList: ReplaySubject<NamespaceSummary[]> = new ReplaySubject<NamespaceSummary[]>(1);

  title: string;

  element: ModuleElement;
  moduleSet: ModuleSet;

  isUpdating = false;

  constructor() {
    const data = this.data;

    this.element = data.module;
    this.moduleSet = data.moduleSet;
  }

  ngOnInit() {
    this.title = this.element.name.toString();
    this.$hashCode = sha256(JSON.stringify({
      name: this.element.name,
      versionNum: this.element.versionNum,
      namespaceId: (!!this.element.namespaceId) ? this.element.namespaceId : undefined
    }));

    this.namespaceService.getNamespaceSummaries(this.moduleSet.libraryId).subscribe(resp => {
      this.namespaceList = resp.filter(e => e.standard);
      initFilter(this.namespaceListFilterCtrl, this.filteredNamespaceList,
        this.namespaceList, (e) => e.uri);
    });
  }

  onUpdateElement() {
    this.isUpdating = true;
    this.service.updateModule(this.element).pipe(finalize(() => {
      this.isUpdating = false;
    })).subscribe(resp => {
      this.dialogRef.close('Updated');
    });
  }

  canUpdate(): boolean {
    if (!this.changed()) {
      return false;
    }
    if (this.element.name.length === 0 || this.nameError()) {
      return false;
    }
    return true;
  }

  nameError(): string | null {
    return moduleNameError(this.element.name);
  }

  cancel() {
    this.dialogRef.close('Canceled');
  }

  onNoClick(): void {
    this.dialogRef.close();
  }

  changed() {
    return this.$hashCode !== sha256(JSON.stringify({
      name: this.element.name,
      versionNum: this.element.versionNum,
      namespaceId: (!!this.element.namespaceId) ? this.element.namespaceId : undefined,
    }));
  }

  deleteModule() {
    if (this.element.directory) {
      const dialogConfig = this.confirmDialogService.newConfig();
      dialogConfig.data.header = 'Discard directory';
      dialogConfig.data.content = ['Are you sure you want to discard this and sub modules?'];
      dialogConfig.data.action = 'Discard anyway';

      this.confirmDialogService.open(dialogConfig).afterClosed()
        .subscribe(result => {
          if (result) {
            this.isUpdating = true;
            this.service.discardModule(this.element)
              .pipe(finalize(() => {
                this.isUpdating = false;
              }))
              .subscribe(_ => {
                this.dialogRef.close('Discarded');
              });
          }
        });
    } else {
      const dialogConfig = this.confirmDialogService.newConfig();
      dialogConfig.data.header = 'Discard file';
      dialogConfig.data.content = ['The CC assigned to this file will also be deleted.'];
      dialogConfig.data.action = 'Discard anyway';

      this.confirmDialogService.open(dialogConfig).afterClosed()
        .subscribe(result => {
          if (result) {
            this.isUpdating = true;
            this.service.discardModule(this.element)
              .pipe(finalize(() => {
                this.isUpdating = false;
              }))
              .subscribe(_ => {
                this.dialogRef.close('Discarded');
              });
          }
        });
    }
  }
}
