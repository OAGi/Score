import { Component, HostListener, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import { FormControl, Validators, FormsModule, ReactiveFormsModule } from '@angular/forms';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Location } from '@angular/common';
import { ActivatedRoute, ParamMap, Router } from '@angular/router';
import { AuthService } from '../../authentication/auth.service';
import { hashCode } from '../../common/utility';
import { NamespaceDetails } from '../domain/namespace';
import { NamespaceService } from '../domain/namespace.service';
import { finalize, switchMap } from 'rxjs/operators';
import { ConfirmDialogService } from '../../common/confirm-dialog/confirm-dialog.service';
import { Title } from '@angular/platform-browser';
import { setAppTitleIfPresent } from '../../common/app-title.strategy';
import { DetailPageComponent } from '../../common/detail-page/detail-page.component';
import { DetailCardComponent } from '../../common/detail-card/detail-card.component';
import { MatFormField, MatLabel, MatError } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { MatCheckbox } from '@angular/material/checkbox';
import { MatButton } from '@angular/material/button';
import { NamespaceListComponent } from '../namespace-list/namespace-list.component';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DetailPageComponent, DetailCardComponent, MatFormField, MatLabel, MatInput, FormsModule, ReactiveFormsModule, MatError, MatCheckbox, MatButton],
  selector: 'score-namespace-detail',
  styleUrl: './namespace-detail.component.css',
  templateUrl: './namespace-detail.component.html'
})
export class NamespaceDetailComponent implements OnInit {
  private service = inject(NamespaceService);
  private snackBar = inject(MatSnackBar);
  private confirmDialogService = inject(ConfirmDialogService);
  private location = inject(Location);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private auth = inject(AuthService);
  private titleService = inject(Title);

  title = 'Namespace Detail';
  disabled: boolean;
  namespace: NamespaceDetails;
  uriForm = new FormControl('');
  hashCode;

  ngOnInit() {
    this.disabled = false;
    this.namespace = new NamespaceDetails();

    // load context scheme
    this.route.paramMap.pipe(
      switchMap((params: ParamMap) =>
        this.service.getNamespaceDetails(params.get('id')))
    ).subscribe(resp => {
      if (!resp) {
        this.redirectToNamespaceList();
        return;
      }

      this.namespace = resp;
      setAppTitleIfPresent(this.titleService, this.namespace.uri, 'Namespace');
      this.uriForm = new FormControl({ value: this.namespace.uri, disabled: !this.namespace.canEdit },
        Validators.pattern('\\w+:(\\/?\\/?)[^\\s]+'));
      this.hashCode = hashCode(resp);
    }, err => {
      if (err.status === 404) {
        this.redirectToNamespaceList();
        return;
      }

      const errorMessage = (err.status === 403) ?
        'You do not have access permission.' : 'Something\'s wrong.';
      this.snackBar.open(errorMessage, '', {
        duration: 3000,
      });
      this.router.navigateByUrl('/namespace');
    });
  }

  private redirectToNamespaceList() {
    this.snackBar.open('The requested namespace is unavailable.', '', {
      duration: 3000,
    });
    this.router.navigateByUrl('/namespace');
  }

  isChanged() {
    if (this.uriForm) {
      this.namespace.uri = this.uriForm.value;
    }
    return this.hashCode !== hashCode(this.namespace);
  }

  isDisabled() {
    return (this.disabled) ||
      (this.namespace.uri === undefined || this.namespace.uri === '' || !this.uriForm.valid);
  }

  back() {
    this.location.back();
  }

  @HostListener('document:keydown', ['$event'])
  handleKeyboardEvent($event: KeyboardEvent) {
    const charCode = $event.key?.toLowerCase();

    // Handle 'Ctrl/Command+S'
    const metaOrCtrlKeyPressed = $event.metaKey || $event.ctrlKey;
    if (metaOrCtrlKeyPressed && charCode === 's') {
      $event.preventDefault();
      $event.stopPropagation();

      this.update();
    }
  }

  get updateDisabled(): boolean {
    return !this.isChanged() || this.isDisabled() || !this.namespace.canEdit;
  }

  update() {
    if (this.updateDisabled) {
      return;
    }

    this.namespace.uri = this.uriForm.value;
    this.service.update(this.namespace).subscribe(_ => {
      this.hashCode = hashCode(this.namespace);
      setAppTitleIfPresent(this.titleService, this.namespace.uri, 'Namespace');
      this.snackBar.open('Updated', '', {
        duration: 3000,
      });
    });
  }

  discard() {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Discard Namespace?';
    dialogConfig.data.content = [
      'Are you sure you want to discard this namespace?',
      'The namespace will be permanently removed.'
    ];
    dialogConfig.data.action = 'Discard';

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (result) {
          this.disabled = true;
          this.service.discard(this.namespace.namespaceId).pipe(finalize(() => {
            this.disabled = false;
          })).subscribe(_ => {
            this.snackBar.open('Discarded', '', {
              duration: 3000,
            });
            this.router.navigateByUrl('/namespace');
          });
        }
      });
  }

}
