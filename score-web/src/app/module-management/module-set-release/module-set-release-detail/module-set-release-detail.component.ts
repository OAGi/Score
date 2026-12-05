import { Location, AsyncPipe } from '@angular/common';
import { Component, HostListener, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import { FormControl, FormsModule, ReactiveFormsModule } from '@angular/forms';
import { MatDialog, MatDialogConfig } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute, ParamMap, Router } from '@angular/router';
import { ReplaySubject } from 'rxjs';
import { finalize, switchMap } from 'rxjs/operators';
import { AuthService } from '../../../authentication/auth.service';
import { ConfirmDialogService } from '../../../common/confirm-dialog/confirm-dialog.service';
import { hashCode, saveAsBlobResponse, SeparatePipe } from '../../../common/utility';
import { ReleaseService } from '../../../release-management/domain/release.service';
import { ModuleSetReleaseDetails, ModuleSetReleaseListRequest, ModuleSetSummary } from '../../domain/module';
import { ModuleService } from '../../domain/module.service';
import { UserToken } from '../../../authentication/domain/auth';
import { PageRequest } from '../../../basis/basis';
import {
  ModuleSetReleaseValidationDialogComponent
} from './module-set-release-validation-dialog/module-set-release-validation-dialog.component';
import { ReleaseSummary } from '../../../release-management/domain/release';
import { Title } from '@angular/platform-browser';
import { setAppTitleIfPresent } from '../../../common/app-title.strategy';
import { DetailPageComponent } from '../../../common/detail-page/detail-page.component';
import { DetailCardComponent } from '../../../common/detail-card/detail-card.component';
import { MatFormField, MatLabel } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { MatSelect } from '@angular/material/select';
import { MatOption } from '@angular/material/autocomplete';
import { MatSelectSearchComponent } from 'ngx-mat-select-search';
import { MatCheckbox } from '@angular/material/checkbox';
import { MatButton } from '@angular/material/button';
import { MatMenuTrigger, MatMenu, MatMenuItem } from '@angular/material/menu';
import { ModuleSetReleaseListComponent } from '../module-set-release-list/module-set-release-list.component';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DetailPageComponent, DetailCardComponent, MatFormField, MatLabel, MatInput, FormsModule, MatSelect, MatOption, MatSelectSearchComponent, ReactiveFormsModule, MatCheckbox, MatButton, MatMenuTrigger, MatMenu, MatMenuItem, AsyncPipe, SeparatePipe],
  selector: 'score-module-set-detail',
  styleUrl: './module-set-release-detail.component.css',
  templateUrl: './module-set-release-detail.component.html'
})
export class ModuleSetReleaseDetailComponent implements OnInit {
  private moduleService = inject(ModuleService);
  private releaseService = inject(ReleaseService);
  private location = inject(Location);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private snackBar = inject(MatSnackBar);
  private dialog = inject(MatDialog);
  private auth = inject(AuthService);
  private confirmDialogService = inject(ConfirmDialogService);
  private titleService = inject(Title);

  title: string;
  isUpdating: boolean;
  moduleSetRelease: ModuleSetReleaseDetails = new ModuleSetReleaseDetails();

  moduleSetListFilterCtrl: FormControl = new FormControl();
  releaseListFilterCtrl: FormControl = new FormControl();
  filteredModuleSetList: ReplaySubject<ModuleSetSummary[]> = new ReplaySubject<ModuleSetSummary[]>(1);
  filteredReleaseList: ReplaySubject<ReleaseSummary[]> = new ReplaySubject<ReleaseSummary[]>(1);
  moduleSetList: ModuleSetSummary[] = [];
  releaseList: ReleaseSummary[] = [];

  private $hashCode: string;

  constructor() {
    this.title = (this.roles.includes('developer')) ? 'Edit Module Set Release' : 'View Module Set Release';
  }

  get isChanged(): boolean {
    return this.$hashCode !== hashCode(this.moduleSetRelease);
  }

  ngOnInit(): void {
    this.isUpdating = true;
    this.moduleSetList = [];
    this.releaseList = [];

    this.route.paramMap.pipe(
      switchMap((params: ParamMap) => {
        const moduleSetReleaseId = Number(params.get('moduleSetReleaseId'));
        return this.moduleService.getModuleSetReleaseDetails(moduleSetReleaseId);
      }))
      .subscribe(moduleSetRelease => {
        if (!moduleSetRelease) {
          this.redirectToModuleSetReleaseList();
          return;
        }

        this.init(moduleSetRelease);
        this.isUpdating = false;

        this.moduleService.getModuleSetSummaries(moduleSetRelease.library.libraryId).subscribe(resp => {
          this.initModuleSetList(resp);
        });

        this.releaseService.getReleaseSummaryList(moduleSetRelease.library.libraryId).subscribe(list => {
          this.initReleaseList(list);
        });
      }, err => {
        this.isUpdating = false;

        if (err.status === 404) {
          this.redirectToModuleSetReleaseList();
          return;
        }

        this.snackBar.open('Something\'s wrong.', '', {
          duration: 3000,
        });
      });
  }

  get userToken(): UserToken {
    return this.auth.getUserToken();
  }

  get roles(): string[] {
    const userToken = this.userToken;
    return (userToken) ? userToken.roles : [];
  }

  init(moduleSetRelease: ModuleSetReleaseDetails) {
    this.moduleSetRelease = moduleSetRelease;
    setAppTitleIfPresent(this.titleService, this.moduleSetRelease.name, 'Module Set Release');
    this.$hashCode = hashCode(this.moduleSetRelease);
  }

  private redirectToModuleSetReleaseList() {
    this.isUpdating = false;
    this.snackBar.open('The requested module set release is unavailable.', '', {
      duration: 3000,
    });
    this.router.navigateByUrl('/module_management/module_set_release');
  }

  initModuleSetList(list: ModuleSetSummary[]) {
    this.moduleSetList.push(...list);
    this.moduleSetListFilterCtrl.valueChanges
      .subscribe(() => {
        let search = this.moduleSetListFilterCtrl.value;
        if (!search) {
          this.filteredModuleSetList.next(this.moduleSetList.slice());
          return;
        } else {
          search = search.toLowerCase();
        }
        this.filteredModuleSetList.next(
          this.moduleSetList.filter(e => e.name.toLowerCase().indexOf(search) > -1)
        );
      });
    this.filteredModuleSetList.next(this.moduleSetList.slice());
  }

  initReleaseList(list: ReleaseSummary[]) {
    this.releaseList.push(...list);
    this.releaseListFilterCtrl.valueChanges
      .subscribe(() => {
        let search = this.releaseListFilterCtrl.value;
        if (!search) {
          this.filteredReleaseList.next(this.releaseList.slice());
          return;
        } else {
          search = search.toLowerCase();
        }
        this.filteredReleaseList.next(
          this.releaseList.filter(e => e.releaseNum.toLowerCase().indexOf(search) > -1)
        );
      });
    this.filteredReleaseList.next(this.releaseList.slice());
  }

  validateSchemas(expressionOption: 'XML' | 'JSON' = 'XML') {
    const dialogConfig = new MatDialogConfig();

    dialogConfig.width = '80vw';
    dialogConfig.autoFocus = false;
    dialogConfig.data = {
      moduleSetReleaseId: this.moduleSetRelease.moduleSetReleaseId,
      expressionOption,
      expressionVersion: expressionOption === 'JSON' ? '2020-12' : undefined
    };
    const dialogRef = this.dialog.open(ModuleSetReleaseValidationDialogComponent, dialogConfig);
    dialogRef.afterClosed().subscribe(result => {
    });
  }

  exportSchemas(expressionOption: 'XML' | 'JSON' = 'XML') {
    this.isUpdating = true;
    const expressionVersion = expressionOption === 'JSON' ? '2020-12' : undefined;
    this.moduleService.export(this.moduleSetRelease.moduleSetReleaseId, expressionOption, expressionVersion).subscribe(resp => {
      saveAsBlobResponse(resp);
      this.isUpdating = false;
    }, err => {
      this.isUpdating = false;
    });
  }

  @HostListener('document:keydown', ['$event'])
  handleKeyboardEvent($event: KeyboardEvent) {
    const charCode = $event.key?.toLowerCase();

    // Handle 'Ctrl/Command+S'
    const metaOrCtrlKeyPressed = $event.metaKey || $event.ctrlKey;
    if (metaOrCtrlKeyPressed && charCode === 's') {
      $event.preventDefault();
      $event.stopPropagation();

      this.updateModuleSetRelease();
    }
  }

  get updateDisabled(): boolean {
    return !this.roles.includes('developer') || !this.isChanged;
  }

  updateModuleSetRelease() {
    if (this.updateDisabled) {
      return;
    }

    /*
     * #1280
     * If there is another default module set release, it shows a dialog to get a confirmation from the user.
     */
    if (this.moduleSetRelease.isDefault) {
      const request = new ModuleSetReleaseListRequest();
      request.page = new PageRequest('lastUpdateTimestamp', 'desc', 0, 10);
      request.library.libraryId = this.moduleSetRelease.library.libraryId;
      request.releaseId = this.moduleSetRelease.release.releaseId;
      request.isDefault = true;
      this.moduleService.getModuleSetReleaseList(request).subscribe(resp => {
        const results = resp.list.filter(e => this.moduleSetRelease.moduleSetReleaseId !== e.moduleSetReleaseId);
        if (results.length > 0) {
          const dialogConfig = this.confirmDialogService.newConfig();
          dialogConfig.data.header = 'Update default module set release?';
          dialogConfig.data.content = [
            'There is another default module set release, \'' + results[0].name + '\' for \'' +
            results[0].releaseNum + '\' branch.',
            'Are you sure you want to update this module set release as a default?',
          ];
          dialogConfig.data.action = 'Update';

          this.confirmDialogService.open(dialogConfig).afterClosed()
            .subscribe(result => {
              if (result) {
                this.doUpdateModuleSetRelease();
              }
            });
        } else {
          this.doUpdateModuleSetRelease();
        }
      });
    } else {
      this.doUpdateModuleSetRelease();
    }
  }

  doUpdateModuleSetRelease() {
    this.moduleService.checkNameUniqueness(
      this.moduleSetRelease.release.releaseId, this.moduleSetRelease.moduleSetReleaseId, this.moduleSetRelease.name
    ).subscribe(hasSameName => {
      if (hasSameName) {

        const dialogConfig = this.confirmDialogService.newConfig();
        dialogConfig.data.header = 'Update module set release?';
        dialogConfig.data.content = [
          'There is another same module set release, \'' + this.moduleSetRelease.name + '\' for \'' +
          this.moduleSetRelease.release.releaseNum + '\' branch.',
          'Are you sure you want to update this module set release?',
        ];
        dialogConfig.data.action = 'Update';

        this.confirmDialogService.open(dialogConfig).afterClosed()
          .subscribe(result => {
            if (result) {
              this._doUpdateModuleSetRelease();
            }
          });
      } else {
        this._doUpdateModuleSetRelease();
      }
    });
  }

  _doUpdateModuleSetRelease() {
    this.isUpdating = true;

    this.moduleService.updateModuleSetRelease(this.moduleSetRelease)
        .pipe(finalize(() => {
          this.isUpdating = false;
        }))
        .subscribe(_ => {
          this.snackBar.open('Updated', '', {
            duration: 3000,
          });

          this.moduleService.getModuleSetReleaseDetails(this.moduleSetRelease.moduleSetReleaseId).subscribe(moduleSetRelease => {
            this.init(moduleSetRelease);
          });
        });
  }

  assignCCs() {
    return this.router.navigateByUrl('/module_management/module_set_release/' + this.moduleSetRelease.moduleSetReleaseId + '/assign');
  }
}
