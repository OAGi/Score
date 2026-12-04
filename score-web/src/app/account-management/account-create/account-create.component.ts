import { Component, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import { AccountListService } from '../domain/account-list.service';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute, Router } from '@angular/router';
import { AccountList } from '../domain/accounts';
import { PendingAccount } from '../domain/pending-list';
import { DetailPageComponent } from '../../common/detail-page/detail-page.component';
import { DetailCardComponent } from '../../common/detail-card/detail-card.component';
import { MatFormField, MatLabel, MatError } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { FormsModule } from '@angular/forms';
import { MatCheckbox } from '@angular/material/checkbox';
import { MatButton } from '@angular/material/button';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DetailPageComponent, DetailCardComponent, MatFormField, MatLabel, MatInput, FormsModule, MatCheckbox, MatError, MatButton],
  selector: 'score-account-create',
  styleUrl: './account-create.component.css',
  templateUrl: './account-create.component.html'
})
export class AccountCreateComponent implements OnInit {
  private service = inject(AccountListService);
  private snackBar = inject(MatSnackBar);
  private route = inject(ActivatedRoute);
  private router = inject(Router);

  title = 'Create Account';
  newPassword: string;
  confirmPassword: string;
  account: AccountList;
  pending: PendingAccount;
  enable = false;

  ngOnInit() {
    this.pending = new PendingAccount(this.route.snapshot.queryParamMap);
    this.account = new AccountList();
    this.newPassword = '';
    this.confirmPassword = '';
  }

  hasMinLengthError(variable: string) {
    return (variable.length < 5);
  }

  hasConfirmPasswordError() {
    return (this.newPassword !== '') && (this.confirmPassword !== '') && (this.newPassword !== this.confirmPassword);
  }

  isDisabled() {
    if (!this.enable) {
      return true;
    }
    if (this.isLinkOauth2()) {
      return false;
    } else {
      return ((this.newPassword === '') || (this.confirmPassword === '') ||
        (this.hasMinLengthError(this.newPassword) || this.hasMinLengthError(this.confirmPassword)) || this.hasConfirmPasswordError());
    }
  }

  create() {
    if (this.enable) {
      this.service.create(this.account, this.newPassword, this.pending).subscribe(_ => {
        this.snackBar.open('Created', '', {
          duration: 3000,
        });
        this.router.navigateByUrl('/account');
      });
    } else {
      this.snackBar.open('You cannot create the account since this Login ID is already taken.', '', {
        duration: 3000,
      });
    }
  }

  changeLogin(loginId: string) {
    this.enable = false;

    if (!loginId?.trim()) {
      return;
    }

    this.service.getAccountNames().subscribe(resp => {
      // Login IDs are not case-sensitive in the database.
      const wanted = loginId.trim().toLowerCase();
      if (resp.some(name => name.toLowerCase() === wanted)) {
        this.snackBar.open('This Login ID is already taken.', '', {
          duration: 3000,
        });
      } else {
        this.enable = true;
      }
    });
  }

  isLinkOauth2(): boolean {
    return this.pending && !!this.pending.appOauth2UserId;
  }
}
