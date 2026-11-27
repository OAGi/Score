import { Component, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import {BieListService} from '../bie-list/domain/bie-list.service';
import {BieListEntry} from '../bie-list/domain/bie-list';
import {ActivatedRoute, Router} from '@angular/router';
import {MatSnackBar} from '@angular/material/snack-bar';
import {MatButton} from '@angular/material/button';
import { BasePageComponent } from '../../common/base-page/base-page.component';
import {MatCardContent} from '@angular/material/card';
import {AuthService} from '../../authentication/auth.service';

/**
 * The page that the link of an ownership transfer request opens. It names the BIE and the user who asked for it, and
 * transfers the BIE only when the owner accepts: the BIE and the user come from the link, which anybody can write.
 */
@Component({
    selector: 'score-bie-accept-ownership-transfer-request',
    templateUrl: 'bie-accept-ownership-transfer-request.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    styleUrls: ['bie-accept-ownership-transfer-request.component.css'],
    imports: [BasePageComponent, MatCardContent, MatButton]
})
export class BieAcceptOwnershipTransferRequestComponent implements OnInit {
  private service = inject(BieListService);
  private auth = inject(AuthService);
  private router = inject(Router);
  private route = inject(ActivatedRoute);
  private snackBar = inject(MatSnackBar);

  loading: boolean;
  /** Whether the transfer is being made. */
  busy = false;

  topLevelAsbiepId: number;
  targetLoginId: string;
  bie: BieListEntry;
  /** Why the request cannot be accepted, or undefined. */
  problem: string;

  ngOnInit(): void {
    const snapshot = this.route.snapshot;
    const idInPath = Number(snapshot.paramMap.get('id'));
    this.topLevelAsbiepId = Number(snapshot.queryParamMap.get('topLevelAsbiepId'));
    this.targetLoginId = snapshot.queryParamMap.get('targetLoginId');

    if (!Number.isInteger(this.topLevelAsbiepId) || this.topLevelAsbiepId <= 0 || !this.targetLoginId) {
      this.problem = 'The link of this request is not valid.';
      return;
    }
    if (idInPath !== this.topLevelAsbiepId) {
      this.problem = 'The link of this request names two different BIEs, so nothing is transferred.';
      return;
    }

    this.loading = true;
    this.service.getBieListByTopLevelAsbiepId(this.topLevelAsbiepId).subscribe(bie => {
      this.loading = false;
      if (!bie) {
        this.problem = 'The requested BIE is unavailable.';
        return;
      }
      this.bie = bie;
    }, err => {
      this.loading = false;
      this.problem = (err.status === 403) ? 'You do not have access permission.' : 'Something\'s wrong.';
    });
  }

  /** Whether the signed-in user owns the BIE, or is an administrator, who can transfer the BIE of anybody. */
  get canTransfer(): boolean {
    if (!this.bie) {
      return false;
    }
    return this.auth.isAdmin() ||
      this.bie.owner?.loginId?.toLowerCase() === this.auth.getUserToken()?.username?.toLowerCase();
  }

  get canAccept(): boolean {
    return !this.problem && !this.busy && this.canTransfer;
  }

  accept() {
    if (!this.canAccept) {
      return;
    }
    this.busy = true;
    this.service.transferOwnership(this.topLevelAsbiepId, this.targetLoginId, true, {
      bie_link: this.bieLink(),
      bie_name: this.bie.den,
    }).subscribe(resp => {
      // The transfer is made. The server says when only the notification e-mail could not be sent.
      const warning = resp?.notificationWarning;
      this.snackBar.open(warning ? 'Transferred, but the notification e-mail was not sent: ' + warning : 'Transferred', '', {
        duration: warning ? 8000 : 3000,
      });
      this.router.navigateByUrl('/profile_bie');
    }, _ => {
      this.busy = false;
    });
  }

  cancel() {
    this.router.navigateByUrl('/profile_bie');
  }

  private bieLink(): string {
    const href = window.location.href;
    return href.substring(0, href.indexOf('/profile_bie')) + '/profile_bie/' + this.topLevelAsbiepId;
  }

}
