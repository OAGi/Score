import { Component, OnInit, inject, ChangeDetectionStrategy, DestroyRef } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '../../authentication/auth.service';
import { ReleaseService } from '../domain/release.service';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Router } from '@angular/router';
import { ReleaseDetails } from '../domain/release';
import { AccountListService } from '../../account-management/domain/account-list.service';
import { FormControl, FormsModule, ReactiveFormsModule } from '@angular/forms';
import { ReplaySubject } from 'rxjs';
import { NamespaceSummary } from '../../namespace-management/domain/namespace';
import { NamespaceService } from '../../namespace-management/domain/namespace.service';
import { LibrarySummary } from '../../library-management/domain/library';
import { LibraryService } from '../../library-management/domain/library.service';
import { loadLibrary, saveLibrary } from '../../common/utility';
import { DetailPageComponent } from '../../common/detail-page/detail-page.component';
import { TitleWithLibrarySelector } from '../../common/title-with-library-selector/title-with-library-selector';
import { DetailCardComponent } from '../../common/detail-card/detail-card.component';
import { MatFormField, MatLabel } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { MatSelect } from '@angular/material/select';
import { MatOption } from '@angular/material/autocomplete';
import { MatSelectSearchComponent } from 'ngx-mat-select-search';
import { MatButton } from '@angular/material/button';
import { AsyncPipe } from '@angular/common';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DetailPageComponent, TitleWithLibrarySelector, DetailCardComponent, MatFormField, MatLabel, MatInput, FormsModule, MatSelect, MatOption, MatSelectSearchComponent, ReactiveFormsModule, MatButton, AsyncPipe],
  selector: 'score-release-list',
  styleUrl: './release-create.component.css',
  templateUrl: './release-create.component.html'
})
export class ReleaseCreateComponent implements OnInit {
  private service = inject(ReleaseService);
  private accountService = inject(AccountListService);
  private namespaceService = inject(NamespaceService);
  private libraryService = inject(LibraryService);
  private snackBar = inject(MatSnackBar);
  private router = inject(Router);
  private auth = inject(AuthService);
  private destroyRef = inject(DestroyRef);

  title = 'Releases Detail';

  releaseDetail = new ReleaseDetails();
  library: LibrarySummary = new LibrarySummary();
  libraries: LibrarySummary[] = [];
  mappedLibraries: { library: LibrarySummary, selected: boolean }[] = [];
  namespaceList: NamespaceSummary[];
  selectedNamespace: NamespaceSummary;
  namespaceListFilterCtrl: FormControl = new FormControl();
  filteredNamespaceList: ReplaySubject<NamespaceSummary[]> = new ReplaySubject<NamespaceSummary[]>(1);
  loading = false;
  states: string[] = ['Draft', 'Final'];

  constructor() {
    this.library.libraryId = 0;
  }

  ngOnInit() {
    this.namespaceListFilterCtrl.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => {
        if (this.namespaceList) {
          this.filterNamespaceList();
        }
      });

    this.libraryService.getLibrarySummaryList().subscribe(libraries => {
      this.initLibraries(libraries);

      this.loadNamespaces();
    });
  }

  filterNamespaceList() {
    let search = this.namespaceListFilterCtrl.value;
    if (!search) {
      this.filteredNamespaceList.next(this.namespaceList.slice());
      return;
    } else {
      search = search.toLowerCase();
    }
    this.filteredNamespaceList.next(
      this.namespaceList.filter(namespaceList => namespaceList.uri.toLowerCase().indexOf(search) > -1)
    );
  }

  initLibraries(libraries: LibrarySummary[]) {
    this.libraries = libraries;
    if (this.libraries.length > 0) {
      const savedLibraryId = loadLibrary(this.auth.getUserToken());
      if (savedLibraryId) {
        this.library = this.libraries.filter(e => e.libraryId === savedLibraryId)[0];
      }
      if (!this.library || !this.library.libraryId) {
        this.library = this.libraries.find(e => e.isDefault) || this.libraries[0];
      }
      if (this.library) {
        saveLibrary(this.auth.getUserToken(), this.library.libraryId);
      }
      this.mappedLibraries = this.libraries.map(e => {
        return { library: e, selected: (this.library.libraryId === e.libraryId) };
      });
    }
  }

  loadNamespaces() {
    this.namespaceService.getNamespaceSummaries(this.library.libraryId).subscribe(namespaceList => {
      this.namespaceList = namespaceList.filter(e => e.standard);
      this.filteredNamespaceList.next(this.namespaceList.slice());
    });
  }

  onLibraryChange(library: LibrarySummary) {
    this.library = library;
    saveLibrary(this.auth.getUserToken(), this.library.libraryId);
    // The namespace belongs to the previous library, so it has to be chosen again.
    this.selectedNamespace = undefined;
    this.releaseDetail.namespaceId = undefined;
    this.loadNamespaces();
  }

  create() {
    if (this.library) {
      this.releaseDetail.libraryId = this.library.libraryId;
    }
    if (this.selectedNamespace) {
      this.releaseDetail.namespaceId = this.selectedNamespace.namespaceId;
    }
    this.service.createRelease(this.releaseDetail).subscribe(resp => {
      if (resp.status === 'success') {
        this.snackBar.open('Created', '', {
          duration: 3000,
        });
        return this.router.navigateByUrl('/release');
      } else {
        this.snackBar.open(resp.statusMessage, '', {
          duration: 3000,
        });
      }
    });
  }

  isDisabled() {
    if (!this.releaseDetail.releaseNum?.trim()) {
      return true;
    }
    if (this.selectedNamespace === undefined || this.selectedNamespace === null) {
      return true;
    }
    return false;
  }
}
