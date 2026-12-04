import { Location, AsyncPipe } from '@angular/common';
import { Component, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute, Router } from '@angular/router';
import { finalize } from 'rxjs/operators';
import { AuthService } from '../../../authentication/auth.service';
import { ConfirmDialogService } from '../../../common/confirm-dialog/confirm-dialog.service';
import { hashCode, initFilter, loadLibrary, saveLibrary, SeparatePipe } from '../../../common/utility';
import { ReleaseService } from '../../../release-management/domain/release.service';
import { ModuleSet, ModuleSetReleaseListRequest, ModuleSetReleaseSummary } from '../../domain/module';
import { moduleNameError } from '../../domain/module-name';
import { ModuleService } from '../../domain/module.service';
import { FormControl, FormsModule, ReactiveFormsModule } from '@angular/forms';
import { forkJoin, ReplaySubject } from 'rxjs';
import { ReleaseSummary } from '../../../release-management/domain/release';
import { LibrarySummary } from '../../../library-management/domain/library';
import { LibraryService } from '../../../library-management/domain/library.service';
import { DetailPageComponent } from '../../../common/detail-page/detail-page.component';
import { TitleWithLibrarySelector } from '../../../common/title-with-library-selector/title-with-library-selector';
import { DetailCardComponent } from '../../../common/detail-card/detail-card.component';
import { MatFormField, MatHint, MatLabel } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { MatCheckbox } from '@angular/material/checkbox';
import { MatSelect } from '@angular/material/select';
import { MatOption } from '@angular/material/autocomplete';
import { MatSelectSearchComponent } from 'ngx-mat-select-search';
import { MatButton } from '@angular/material/button';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DetailPageComponent, TitleWithLibrarySelector, DetailCardComponent, MatFormField, MatHint, MatLabel, MatInput, FormsModule, MatCheckbox, MatSelect, MatOption, MatSelectSearchComponent, ReactiveFormsModule, MatButton, AsyncPipe, SeparatePipe],
  selector: 'score-module-set-create',
  styleUrl: './module-set-create.component.css',
  templateUrl: './module-set-create.component.html'
})
export class ModuleSetCreateComponent implements OnInit {
  private service = inject(ModuleService);
  private location = inject(Location);
  private releaseService = inject(ReleaseService);
  private libraryService = inject(LibraryService);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private snackBar = inject(MatSnackBar);
  private dialog = inject(MatDialog);
  private auth = inject(AuthService);
  private confirmDialogService = inject(ConfirmDialogService);

  title = 'Create Module Set';
  isUpdating: boolean;
  moduleSet: ModuleSet = new ModuleSet();
  moduleSetReleaseList: ModuleSetReleaseSummary[] = [];
  releaseList: ReleaseSummary[] = [];
  libraries: LibrarySummary[] = [];
  mappedLibraries: { library: LibrarySummary, selected: boolean }[] = [];

  request: ModuleSetReleaseListRequest = new ModuleSetReleaseListRequest();
  moduleSetReleaseListFilterCtrl: FormControl = new FormControl();
  releaseListFilterCtrl: FormControl = new FormControl();
  filteredModuleSetReleaseList: ReplaySubject<ModuleSetReleaseSummary[]> = new ReplaySubject<ModuleSetReleaseSummary[]>(1);
  filteredReleaseList: ReplaySubject<ReleaseSummary[]> = new ReplaySubject<ReleaseSummary[]>(1);

  private $hashCode: string;

  get canCreate(): boolean {
    if (!this.moduleSet) {
      return false;
    }
    if (this.moduleSet.createModuleSetRelease) {
      if (!this.moduleSet.targetReleaseId) {
        return false;
      }
      if (!this.moduleSet.targetModuleSetReleaseId) {
        return false;
      }
    }

    return !!this.moduleSet.name && this.moduleSet.name.trim().length > 0 && !this.nameError;
  }

  get nameError(): string | null {
    return moduleNameError(this.moduleSet?.name?.trim(), 'Module Set');
  }

  ngOnInit(): void {
    this.moduleSetReleaseList = [];
    this.releaseList = [];
    this.init(this.moduleSet);

    this.request.page.pageIndex = -1;
    this.request.page.pageSize = -1;

    this.libraryService.getLibrarySummaryList().subscribe(libraries => {
      this.initLibraries(libraries);

      this.loadModuleSetReleaseListAndReleaseList();
    });
  }

  loadModuleSetReleaseListAndReleaseList(): void {
    forkJoin([
      this.service.getModuleSetReleaseSummaries(this.request.library.libraryId),
      this.releaseService.getReleaseSummaryList(this.request.library.libraryId),
    ]).subscribe(([moduleSetReleaseList, releaseList]) => {
      // Sorting by ID desc
      this.moduleSetReleaseList = moduleSetReleaseList.sort((a, b) => b.moduleSetReleaseId - a.moduleSetReleaseId);
      initFilter(this.moduleSetReleaseListFilterCtrl, this.filteredModuleSetReleaseList, this.moduleSetReleaseList,
          (e) => e.name + ' ' + e.release.releaseNum);

      this.initReleases(releaseList);
    });
  }

  init(moduleSet: ModuleSet) {
    this.moduleSet = moduleSet;
    this.$hashCode = hashCode(this.moduleSet);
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
    this.moduleSet.targetReleaseId = undefined;
    this.moduleSet.targetModuleSetReleaseId = undefined;
    initFilter(this.releaseListFilterCtrl, this.filteredReleaseList, this.releaseList, (e) => e.releaseNum);
  }

  onLibraryChange(library: LibrarySummary) {
    this.request.library = library;
    saveLibrary(this.auth.getUserToken(), this.request.library.libraryId);
    this.loadModuleSetReleaseListAndReleaseList();
  }

  createModuleSet() {
    if (!this.canCreate) {
      return;
    }

    this.moduleSet.libraryId = this.request.library.libraryId;
    this.isUpdating = true;

    this.service.createModuleSet(this.moduleSet)
      .pipe(finalize(() => {
        this.isUpdating = false;
      }))
      .subscribe(moduleSet => {
        this.snackBar.open('Created', '', {
          duration: 3000,
        });
        this.router.navigateByUrl('/module_management/module_set');
      });
  }

}
