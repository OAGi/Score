import { Component, HostListener, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute, ParamMap, Router } from '@angular/router';
import { of } from 'rxjs';
import { AccountDetails } from '../domain/accounts';
import { AccountListService } from '../domain/account-list.service';
import { finalize, switchMap } from 'rxjs/operators';
import { AuthService } from '../../authentication/auth.service';
import { ConfirmDialogService } from '../../common/confirm-dialog/confirm-dialog.service';
import { Title } from '@angular/platform-browser';
import { setAppTitleIfPresent } from '../../common/app-title.strategy';
import { DetailPageComponent } from '../../common/detail-page/detail-page.component';
import { MatCard, MatCardContent } from '@angular/material/card';
import { MatFormField, MatLabel, MatError, MatHint } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { FormsModule } from '@angular/forms';
import { MatCheckbox } from '@angular/material/checkbox';
import { MatButton } from '@angular/material/button';
import { MatTooltip } from '@angular/material/tooltip';
import { AccountListComponent } from '../account-list/account-list.component';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DetailPageComponent, MatCard, MatCardContent, MatFormField, MatLabel, MatInput, FormsModule, MatCheckbox, MatError, MatButton, MatTooltip, MatHint],
  selector: 'score-account-detail',
  styleUrl: './account-detail.component.css',
  templateUrl: './account-detail.component.html'
})
export class AccountDetailComponent implements OnInit {
  private service = inject(AccountListService);
  private auth = inject(AuthService);
  private confirmDialogService = inject(ConfirmDialogService);
  private snackBar = inject(MatSnackBar);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private titleService = inject(Title);

  title = 'Edit Account';
  accountId;
  account: AccountDetails;
  newPassword: string;
  confirmPassword: string;
  loading: boolean;

  ngOnInit() {
    this.route.paramMap.pipe(
      switchMap((params: ParamMap) => of(Number(params.get('id'))))
    ).subscribe(accountId => {
      this.loading = true;
      this.service.getAccount(accountId).pipe(finalize(() => {
        this.loading = false;
      })).subscribe(resp => {
        if (!resp) {
          this.redirectToAccountList();
          return;
        }

        this.account = resp;
        setAppTitleIfPresent(this.titleService, this.account.loginId, 'Account');
      }, err => {
        if (err.status === 404) {
          this.redirectToAccountList();
          return;
        }

        this.snackBar.open('Something\'s wrong.', '', {
          duration: 3000,
        });
      });
    });

    this.newPassword = '';
    this.confirmPassword = '';
  }

  private redirectToAccountList() {
    this.loading = false;
    this.snackBar.open('The requested account is unavailable.', '', {
      duration: 3000,
    });
    this.router.navigateByUrl('/account');
  }

  get isOAuth2User(): boolean {
    return this.account && (!!this.account.oAuth2UserId && this.account.oAuth2UserId > 0);
  }

  hasMinLengthError(variable: string) {
    return (variable.length < 5);
  }

  hasConfirmPasswordError() {
    return (this.newPassword !== this.confirmPassword);
  }

  isDisabled() {
    if (this.account && !this.account.loginId?.trim()) {
      return true;
    }
    if ((this.newPassword === '') && (this.confirmPassword === '')) {
      return false;
    } else {
      return ((this.hasMinLengthError(this.newPassword) || this.hasMinLengthError(this.confirmPassword)) || this.hasConfirmPasswordError());
    }
  }

  get isOwnAccount(): boolean {
    return !!this.account && this.account.loginId === this.auth.getUserToken()?.username;
  }

  get isAdmin(): boolean {
    return this.auth.isAdmin();
  }

  get canRemove(): boolean {
    return !this.account.hasData;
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
    return this.isDisabled();
  }

  update() {
    if (this.updateDisabled) {
      return;
    }

    this.service.update(this.account.userId,
        this.account.loginId,
        this.account.username, this.account.organization,
        this.account.admin,
        this.newPassword).subscribe(_ => {

      this.snackBar.open('Updated', '', {
        duration: 3000,
      });
      this.router.navigateByUrl('/account');
    });
  }

  setEnable(val: boolean) {
    this.service.setEnable(this.account.userId, val).subscribe(_ => {
      this.snackBar.open((val) ? 'Enabled' : 'Disabled', '', {
        duration: 3000,
      });

      this.account.enabled = val;
    });
  }

  disassociateSSO() {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Disassociate SSO?';
    dialogConfig.data.content = ['Are you sure you want to disassociate SSO from this user?'];
    dialogConfig.data.action = 'Disassociate';

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (!result) {
          return;
        }

        this.service.delink(this.account.userId).subscribe(_ => {
          this.snackBar.open('Disassociated', '', {
            duration: 3000,
          });
          this.router.navigateByUrl('/account');
        });
      });
  }

  removeAccount() {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Remove account?';
    dialogConfig.data.content = ['The removed account cannot be recovered.', 'Are you sure you want to remove this account?'];
    dialogConfig.data.action = 'Remove';

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (!result) {
          return;
        }

        this.service.remove(this.account.userId).subscribe(_ => {
          this.snackBar.open('Removed', '', {
            duration: 3000,
          });
          this.router.navigateByUrl('/account');
        });
      });
  }
}
