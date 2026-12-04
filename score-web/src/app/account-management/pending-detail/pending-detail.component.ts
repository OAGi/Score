import { HttpParams } from '@angular/common/http';
import { Component, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import { MatDialog, MatDialogConfig } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute, ParamMap, Router } from '@angular/router';
import { ConfirmDialogComponent } from '../../common/confirm-dialog/confirm-dialog.component';
import { ConfirmDialogConfig } from '../../common/confirm-dialog/confirm-dialog.domain';
import { base64Encode } from '../../common/utility';
import { AccountListDialogComponent } from '../account-list-dialog/account-list-dialog.component';
import { PendingAccount } from '../domain/pending-list';
import { switchMap } from 'rxjs/operators';
import { PendingListService } from '../domain/pending-list.service';
import { DetailPageComponent } from '../../common/detail-page/detail-page.component';
import { DetailCardComponent } from '../../common/detail-card/detail-card.component';
import { MatFormField, MatLabel } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { FormsModule } from '@angular/forms';
import { MatButton } from '@angular/material/button';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DetailPageComponent, DetailCardComponent, MatFormField, MatLabel, MatInput, FormsModule, MatButton],
  selector: 'score-account-detail',
  styleUrl: './pending-detail.component.css',
  templateUrl: './pending-detail.component.html'
})
export class PendingDetailComponent implements OnInit {
  private service = inject(PendingListService);
  private snackBar = inject(MatSnackBar);
  private route = inject(ActivatedRoute);
  private dialog = inject(MatDialog);
  private router = inject(Router);

  title = 'Review Pending Account';
  pending: PendingAccount;
  loading = false;

  ngOnInit() {
    this.loading = true;
    this.route.paramMap.pipe(
      switchMap((params: ParamMap) =>
        this.service.getPending(Number(params.get('id'))))
    ).subscribe(resp => {
      if (!resp) {
        this.redirectToPendingList();
        return;
      }

      this.pending = resp;
      this.loading = false;
    }, err => {
      this.loading = false;

      if (err.status === 404) {
        this.redirectToPendingList();
        return;
      }

      this.snackBar.open('Something\'s wrong.', '', {
        duration: 3000,
      });
    });
  }

  private redirectToPendingList() {
    this.loading = false;
    this.snackBar.open('The requested pending account is unavailable.', '', {
      duration: 3000,
    });
    this.router.navigateByUrl('/account/pending');
  }

  linkToAccount() {
    const dialogConfig = new MatDialogConfig();
    dialogConfig.width = '100%';
    dialogConfig.maxWidth = '100%';
    dialogConfig.height = '100%';
    dialogConfig.maxHeight = '100%';
    dialogConfig.data = this.pending;
    const dialogRef = this.dialog.open(AccountListDialogComponent, dialogConfig);

    dialogRef.afterClosed().subscribe(msg => {
      if (msg) {
        this.service.getPending(this.pending.appOauth2UserId).subscribe(resp => {
          this.pending = resp;
        });
        this.snackBar.open(msg, '', {
          duration: 3000,
        });
      }
    });
  }

  createNewAccount() {
    let params = new HttpParams();
    params = params.set('appOauth2UserId', String(this.pending.appOauth2UserId));
    if (this.pending.name) {
      params = params.set('name', this.pending.name);
    }
    if (this.pending.nickname) {
      params = params.set('nickname', this.pending.nickname);
    }
    if (this.pending.preferredUsername) {
      params = params.set('preferredUsername', this.pending.preferredUsername);
    }
    if (this.pending.email) {
      params = params.set('email', this.pending.email);
    }
    if (this.pending.sub) {
      params = params.set('sub', this.pending.sub);
    }

    this.router.navigateByUrl('account/create?q=' + base64Encode(params.toString()));
  }

  reject() {
    const dialogConfig = new MatDialogConfig();
    dialogConfig.panelClass = ['confirm-dialog'];
    dialogConfig.autoFocus = false;
    dialogConfig.data = new ConfirmDialogConfig();
    dialogConfig.data.header = 'Confirm reject';
    dialogConfig.data.content = [
      'Are you sure you want to reject this user?'
    ];

    dialogConfig.data.action = 'Reject anyway';

    this.dialog.open(ConfirmDialogComponent, dialogConfig).afterClosed()
      .subscribe(result => {
        if (result) {
          this.pending.rejected = true;

          this.service.update(this.pending).subscribe(resp => {
            this.snackBar.open('Rejected', '', {
              duration: 3000,
            });
            this.pending = resp;
            this.router.navigateByUrl('/account/pending');
          });
        }
      });
  }

  get status(): string {
    if (!this.pending) {
      return '';
    }

    if (this.pending.rejected) {
      return 'Rejected';
    }
    if (this.pending.appUserId) {
      return 'Linked';
    }

    return 'Pending';
  }

}
