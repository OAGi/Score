import { Location, AsyncPipe } from '@angular/common';
import { Component, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import { FormControl, FormsModule, ReactiveFormsModule } from '@angular/forms';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute, Router } from '@angular/router';
import { forkJoin, ReplaySubject } from 'rxjs';
import { finalize } from 'rxjs/operators';
import { AuthService } from '../../../authentication/auth.service';
import { ConfirmDialogService } from '../../../common/confirm-dialog/confirm-dialog.service';
import { hashCode, initFilter, loadLibrary, saveLibrary, SeparatePipe } from '../../../common/utility';
import { ReleaseService } from '../../../release-management/domain/release.service';
import { ModuleSetRelease, ModuleSetReleaseListRequest, ModuleSetReleaseSummary, ModuleSetSummary } from '../../domain/module';
import { ModuleService } from '../../domain/module.service';
import { PageRequest } from '../../../basis/basis';
import { ReleaseSummary } from '../../../release-management/domain/release';
import { LibrarySummary } from '../../../library-management/domain/library';
import { LibraryService } from '../../../library-management/domain/library.service';
import { DetailPageComponent } from '../../../common/detail-page/detail-page.component';
import { TitleWithLibrarySelector } from '../../../common/title-with-library-selector/title-with-library-selector';
import { DetailCardComponent } from '../../../common/detail-card/detail-card.component';
import { MatFormField, MatLabel } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { MatSelect } from '@angular/material/select';
import { MatOption } from '@angular/material/autocomplete';
import { MatSelectSearchComponent } from 'ngx-mat-select-search';
import { MatCheckbox } from '@angular/material/checkbox';
import { MatButton } from '@angular/material/button';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DetailPageComponent, TitleWithLibrarySelector, DetailCardComponent, MatFormField, MatLabel, MatInput, FormsModule, MatSelect, MatOption, MatSelectSearchComponent, ReactiveFormsModule, MatCheckbox, MatButton, AsyncPipe, SeparatePipe],
  selector: 'score-module-set-create',
  styleUrl: './module-set-release-create.component.css',
  templateUrl: './module-set-release-create.component.html'
})
export class ModuleSetReleaseCreateComponent implements OnInit {
  private moduleService = inject(ModuleService);
  private releaseService = inject(ReleaseService);
  private libraryService = inject(LibraryService);
  private location = inject(Location);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private snackBar = inject(MatSnackBar);
  private dialog = inject(MatDialog);
  private auth = inject(AuthService);
  private confirmDialogService = inject(ConfirmDialogService);

  title = 'Create Module Set Release';
  isUpdating: boolean;
  moduleSetRelease: ModuleSetRelease = new ModuleSetRelease();

  copyFromOther = false;

  moduleSetListFilterCtrl: FormControl = new FormControl();
  releaseListFilterCtrl: FormControl = new FormControl();
  moduleSetReleaseListFilterCtrl: FormControl = new FormControl();
  filteredModuleSetList: ReplaySubject<ModuleSetSummary[]> = new ReplaySubject<ModuleSetSummary[]>(1);
  filteredReleaseList: ReplaySubject<ReleaseSummary[]> = new ReplaySubject<ReleaseSummary[]>(1);
  filteredModuleSetReleaseList: ReplaySubject<ModuleSetReleaseSummary[]> = new ReplaySubject<ModuleSetReleaseSummary[]>(1);
  moduleSetList: ModuleSetSummary[] = [];
  releaseList: ReleaseSummary[] = [];
  libraries: LibrarySummary[] = [];
  mappedLibraries: { library: LibrarySummary, selected: boolean }[] = [];
  moduleSetReleaseList: ModuleSetReleaseSummary[] = [];
  copyTargetModuleSetRelease: ModuleSetRelease;

  request = new ModuleSetReleaseListRequest();

  private $hashCode: string;

  get canCreate(): boolean {
    if (this.copyFromOther) {
      if (!this.copyTargetModuleSetRelease) {
        return false;
      }
    }
    return this.moduleSetRelease.releaseId !== undefined && this.moduleSetRelease.moduleSetId !== undefined;
  }

  ngOnInit(): void {
    this.moduleSetList = [];
    this.releaseList = [];
    this.init(this.moduleSetRelease);

    this.request.page.pageIndex = -1;
    this.request.page.pageSize = -1;

    this.libraryService.getLibrarySummaryList().subscribe(libraries => {
      this.initLibraries(libraries);

      this.loadModuleSetReleaseListAndReleaseList();
    });
  }

  loadModuleSetReleaseListAndReleaseList() {
    forkJoin([
      this.moduleService.getModuleSetSummaries(this.request.library.libraryId),
      this.releaseService.getReleaseSummaryList(this.request.library.libraryId),
      this.moduleService.getModuleSetReleaseSummaries(this.request.library.libraryId)
    ]).subscribe(([moduleSetList, releaseList, moduleSetReleaseList]) => {
      // Sorting by ID desc
      this.moduleSetList = moduleSetList.sort((a, b) => b.moduleSetId - a.moduleSetId);
      initFilter(this.moduleSetListFilterCtrl, this.filteredModuleSetList, this.moduleSetList, (e) => e.name);

      this.initReleases(releaseList);

      // Sorting by ID desc
      this.moduleSetReleaseList = moduleSetReleaseList.sort((a, b) => b.moduleSetReleaseId - a.moduleSetReleaseId);
      initFilter(this.moduleSetReleaseListFilterCtrl, this.filteredModuleSetReleaseList, this.moduleSetReleaseList,
        (e) => e.name + ' ' + e.release.releaseNum);
    });
  }

  init(moduleSetRelease: ModuleSetRelease) {
    this.moduleSetRelease = moduleSetRelease;
    this.$hashCode = hashCode(this.moduleSetRelease);
  }

  initLibraries(libraries: LibrarySummary[]) {
    this.libraries = libraries;
    if (this.libraries.length > 0) {
      const savedLibraryId = loadLibrary(this.auth.getUserToken());
      if (savedLibraryId) {
        this.request.library = this.libraries.filter(e => e.libraryId === savedLibraryId)[0];
      }
      if (!this.request.library || !this.request.library.libraryId) {
        this.request.library = this.libraries.find(e => e.isDefault) || this.libraries[0];
      }
      if (this.request.library) {
        saveLibrary(this.auth.getUserToken(), this.request.library.libraryId);
      }
      this.mappedLibraries = this.libraries.map(e => {
        return { library: e, selected: (this.request.library.libraryId === e.libraryId) };
      });
    }
  }

  initReleases(releases: ReleaseSummary[]) {
    this.releaseList = releases;
    this.moduleSetRelease.moduleSetId = undefined;
    this.moduleSetRelease.releaseId = undefined;
    this.copyTargetModuleSetRelease = undefined;
    initFilter(this.releaseListFilterCtrl, this.filteredReleaseList, this.releaseList, (e) => e.releaseNum);
  }

  onLibraryChange(library: LibrarySummary) {
    this.request.library = library;
    saveLibrary(this.auth.getUserToken(), this.request.library.libraryId);
    this.loadModuleSetReleaseListAndReleaseList();
  }

  createModuleSetRelease() {
    if (!this.canCreate) {
      return;
    }

    /*
     * #1280
     * If there is another default module set release, it shows a dialog to get a confirmation from the user.
     */
    if (this.moduleSetRelease.isDefault) {
      const request = new ModuleSetReleaseListRequest();
      request.page = new PageRequest('lastUpdateTimestamp', 'desc', 0, 10);
      request.library = this.request.library;
      request.releaseId = this.moduleSetRelease.releaseId;
      request.isDefault = true;
      this.moduleService.getModuleSetReleaseList(request).subscribe(resp => {
        if (resp.length > 0) {
          const dialogConfig = this.confirmDialogService.newConfig();
          dialogConfig.data.header = 'Create default module set release?';
          dialogConfig.data.content = [
            'There is another default module set release, \'' + resp.list[0].name + '\' for \'' +
            resp.list[0].releaseNum + '\' branch.',
            'Are you sure you want to create this module set release as a default?',
          ];
          dialogConfig.data.action = 'Create';

          this.confirmDialogService.open(dialogConfig).afterClosed()
            .subscribe(result => {
              if (result) {
                this.doCreateModuleSetRelease();
              }
            });
        } else {
          this.doCreateModuleSetRelease();
        }
      });
    } else {
      this.doCreateModuleSetRelease();
    }
  }

  doCreateModuleSetRelease() {
    const name = this.moduleSetRelease.moduleSetReleaseName;
    if (!name) {
      this._doCreateModuleSetRelease();
      return;
    }
    this.moduleService.checkNameUniqueness(this.moduleSetRelease.releaseId, undefined, name).subscribe(hasSameName => {
      if (hasSameName) {

        const releaseNum = this.releaseList.find(e => e.releaseId === this.moduleSetRelease.releaseId)?.releaseNum;
        const dialogConfig = this.confirmDialogService.newConfig();
        dialogConfig.data.header = 'Create module set release?';
        dialogConfig.data.content = [
          'There is another same module set release, \'' + name + '\' for \'' +
          releaseNum + '\' branch.',
          'Are you sure you want to create this module set release?',
        ];
        dialogConfig.data.action = 'Create';

        this.confirmDialogService.open(dialogConfig).afterClosed()
          .subscribe(result => {
            if (result) {
              this._doCreateModuleSetRelease();
            }
          });
      } else {
        this._doCreateModuleSetRelease();
      }
    });
  }

  _doCreateModuleSetRelease() {
    this.isUpdating = true;

    let basedModuleSetReleaseId;
    if (this.copyFromOther && this.copyTargetModuleSetRelease) {
      basedModuleSetReleaseId = this.copyTargetModuleSetRelease.moduleSetReleaseId;
    }

    this.moduleService.createModuleSetRelease(this.moduleSetRelease, basedModuleSetReleaseId)
      .pipe(finalize(() => {
        this.isUpdating = false;
      }))
      .subscribe(_ => {
        this.snackBar.open('Created', '', {
          duration: 3000,
        });
        this.router.navigateByUrl('/module_management/module_set_release');
      });
  }

}
