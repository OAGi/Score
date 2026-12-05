import { Component, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import { FormControl, Validators, FormsModule, ReactiveFormsModule } from '@angular/forms';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Location } from '@angular/common';
import { ActivatedRoute, Router } from '@angular/router';
import { AuthService } from '../../authentication/auth.service';
import { NamespaceDetails } from '../domain/namespace';
import { NamespaceService } from '../domain/namespace.service';
import { LibrarySummary } from '../../library-management/domain/library';
import { LibraryService } from '../../library-management/domain/library.service';
import { loadLibrary, saveLibrary } from '../../common/utility';
import { DetailPageComponent } from '../../common/detail-page/detail-page.component';
import { TitleWithLibrarySelector } from '../../common/title-with-library-selector/title-with-library-selector';
import { DetailCardComponent } from '../../common/detail-card/detail-card.component';
import { MatFormField, MatLabel, MatError } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { MatCheckbox } from '@angular/material/checkbox';
import { MatButton } from '@angular/material/button';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DetailPageComponent, TitleWithLibrarySelector, DetailCardComponent, MatFormField, MatLabel, MatInput, FormsModule, ReactiveFormsModule, MatError, MatCheckbox, MatButton],
  selector: 'score-namespace-create',
  styleUrl: './namespace-create.component.css',
  templateUrl: './namespace-create.component.html'
})
export class NamespaceCreateComponent implements OnInit {
  private service = inject(NamespaceService);
  private libraryService = inject(LibraryService);
  private location = inject(Location);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private auth = inject(AuthService);
  private snackBar = inject(MatSnackBar);

  title = 'Create Namespace';
  disabled: boolean;
  library: LibrarySummary = new LibrarySummary();
  libraries: LibrarySummary[] = [];
  mappedLibraries: { library: LibrarySummary, selected: boolean }[] = [];
  namespace: NamespaceDetails;
  uriForm: FormControl;
  hashCode;

  ngOnInit() {
    this.disabled = false;
    this.namespace = new NamespaceDetails();
    this.uriForm = new FormControl(this.namespace.uri, Validators.pattern('\\w+:(\\/?\\/?)[^\\s]+'));

    this.libraryService.getLibrarySummaryList().subscribe(libraries => {
      this.initLibraries(libraries);
    });
  }

  isDisabled() {
    return !this.uriForm.valid;
  }

  get isDeveloper(): boolean {
    return this.auth.getUserToken().roles.includes('developer');
  }

  back() {
    this.location.back();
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

  onLibraryChange(library: LibrarySummary) {
    this.library = library;
    saveLibrary(this.auth.getUserToken(), this.library.libraryId);
  }

  create() {
    this.namespace.libraryId = this.library.libraryId;
    this.namespace.uri = this.uriForm.value;
    this.service.create(this.namespace).subscribe(_ => {
      this.snackBar.open('Created', '', {
        duration: 3000,
      });
      this.router.navigateByUrl('/namespace');
    });
  }

}
