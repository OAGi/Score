import { Component, inject, ChangeDetectionStrategy } from '@angular/core';
import { LibraryDetails } from '../domain/library';
import { FormControl, Validators, FormsModule, ReactiveFormsModule } from '@angular/forms';
import { LibraryService } from '../domain/library.service';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ConfirmDialogService } from '../../common/confirm-dialog/confirm-dialog.service';
import { Location } from '@angular/common';
import { ActivatedRoute, Router } from '@angular/router';
import { AuthService } from '../../authentication/auth.service';
import { DetailPageComponent } from '../../common/detail-page/detail-page.component';
import { DetailCardComponent } from '../../common/detail-card/detail-card.component';
import { MatFormField, MatLabel, MatError } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { MatButton } from '@angular/material/button';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DetailPageComponent, DetailCardComponent, MatFormField, MatLabel, MatInput, FormsModule, ReactiveFormsModule, MatError, MatButton],
  selector: 'score-library-create',
  styleUrl: './library-create.component.css',
  templateUrl: './library-create.component.html'
})
export class LibraryCreateComponent {
  private readonly uriPattern = '\\w+:(\\/?\\/?)[^\\s]+';
  private service = inject(LibraryService);
  private snackBar = inject(MatSnackBar);
  private confirmDialogService = inject(ConfirmDialogService);
  private location = inject(Location);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private auth = inject(AuthService);

  title = 'Create Library';
  loading = false;
  library: LibraryDetails;
  linkForm = new FormControl('');
  namespaceUriForm = new FormControl('');
  namespacePrefixForm = new FormControl('');

  ngOnInit() {
    this.library = new LibraryDetails();

    this.linkForm = new FormControl({ value: this.library.link, disabled: !this.isAdmin },
        Validators.pattern(this.uriPattern));
    this.namespaceUriForm = new FormControl({ value: this.library.namespaceUri, disabled: !this.isAdmin },
        [Validators.required, Validators.pattern(this.uriPattern)]);
    this.namespacePrefixForm = new FormControl({ value: this.library.namespacePrefix, disabled: !this.isAdmin });
  }

  get isDisabled() {
    return (!this.library.name?.trim()) ||
        (!this.linkForm.valid) ||
        (!this.namespaceUriForm.valid) ||
        (!this.library.organization) ||
        (!this.library.domain) ||
        (!this.library.type?.trim());
  }

  back() {
    this.location.back();
  }

  get isAdmin(): boolean {
    return this.auth.isAdmin();
  }

  create() {
    if (this.isDisabled) {
      return;
    }

    this.loading = true;
    this.library.link = this.linkForm.value;
    this.library.namespaceUri = this.namespaceUriForm.value?.trim();
    this.library.namespacePrefix = this.namespacePrefixForm.value?.trim() || '';
    this.service.create(this.library).subscribe(_ => {
      this.snackBar.open('Created', '', {
        duration: 3000,
      });
      this.loading = false;
      this.router.navigateByUrl('/library');
    }, error => {
      this.loading = false;
      throw error;
    });
  }

}
