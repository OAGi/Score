import { Component, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import { bieWorkItemCard } from '../../common/state-dashboard/bie-work-item-card';
import { WorkItemCard } from '../../common/state-dashboard/work-item-card.component';
import { BieListService } from '../bie-list/domain/bie-list.service';
import { BieListEntry } from '../bie-list/domain/bie-list';
import { ActivatedRoute, Router } from '@angular/router';
import { MatSnackBar } from '@angular/material/snack-bar';
import { OwnershipTransferRequestComponent, RequestWarning } from '../../common/ownership-transfer-request/ownership-transfer-request.component';
import { AuthService } from '../../authentication/auth.service';
import { MailService } from '../../common/score-mail.service';

/**
 * The page that the link of an ownership transfer request opens. It names the BIE and the user who asked for it, and
 * transfers the BIE only when the owner accepts. The link carries only the token of the request: the BIE and the user are what
 * the server stored when it sent the mail, so a link that is written or changed by hand names nothing.
 */
@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [OwnershipTransferRequestComponent],
  selector: 'score-bie-accept-ownership-transfer-request',
  templateUrl: 'bie-accept-ownership-transfer-request.component.html'
})
export class BieAcceptOwnershipTransferRequestComponent implements OnInit {
  private service = inject(BieListService);
  private auth = inject(AuthService);
  private mail = inject(MailService);
  private router = inject(Router);
  private route = inject(ActivatedRoute);
  private snackBar = inject(MatSnackBar);

  loading: boolean;
  /** Whether the transfer is being made. */
  busy = false;

  /** The token of the request, which the link carries. */
  token: string;
  topLevelAsbiepId: number;
  targetLoginId: string;
  bie: BieListEntry;
  /** What the page shows of the BIE (the card of the home page) and of what the user cannot do; made once the BIE is read. */
  item: WorkItemCard | undefined;
  warnings: RequestWarning[] = [];
  /** Why the request cannot be accepted, or undefined. */
  problem: string;

  ngOnInit(): void {
    const snapshot = this.route.snapshot;
    const idInPath = Number(snapshot.paramMap.get('id'));
    this.token = snapshot.queryParamMap.get('q');

    if (!this.token) {
      this.refuse('invalid');
      return;
    }

    this.loading = true;
    this.mail.getOwnershipTransferRequest(this.token).subscribe(request => {
      if (request.status !== 'PENDING') {
        this.loading = false;
        this.refuse(request.status === 'ANSWERED' ? 'answered' : 'changed');
        return;
      }
      if (request.subjectType !== 'BIE' || Number(request.subjectId) !== idInPath) {
        this.loading = false;
        this.refuse('invalid');
        return;
      }
      this.topLevelAsbiepId = Number(request.subjectId);
      this.targetLoginId = request.requesterLoginId;
      this.loadBie();
    }, err => {
      this.loading = false;
      this.refuse(err.status === 403 ? 'denied' : 'invalid');
    });
  }

  /**
   * The link cannot be used: the page gives way to the screen of the refusal, which fills the page like the sign-in page does.
   * The server tells only the owner (or an administrator) that the request was answered or that the owner has changed; a user
   * whom it refuses (403) is told so, and every other reason (a written, changed or expired link) is an invalid request.
   */
  private refuse(reason: 'denied' | 'invalid' | 'answered' | 'changed'): void {
    this.router.navigate(['/request-unavailable'], { queryParams: { reason }, replaceUrl: true });
  }

  private loadBie(): void {
    this.service.getBieListByTopLevelAsbiepId(this.topLevelAsbiepId).subscribe(bie => {
      this.loading = false;
      if (!bie) {
        this.problem = 'The requested BIE is unavailable.';
        return;
      }
      this.bie = bie;
      this.item = bieWorkItemCard(bie);
      this.warnings = !this.canTransfer
        ? [{ id: 'not-owner', text: 'You are not the owner of this BIE, so you cannot transfer it.' }]
        : (!this.inTransferableState
          ? [{ id: 'not-wip', text: `Only a BIE in the 'WIP' state can be transferred, and this one is in the '${bie.state}' state.` }]
          : []);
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

  /** The owner can transfer a BIE only in the 'WIP' state; an administrator can in any state. */
  get inTransferableState(): boolean {
    return this.auth.isAdmin() || this.bie?.state === 'WIP';
  }

  get canAccept(): boolean {
    return !this.problem && !this.busy && this.canTransfer && this.inTransferableState;
  }

  accept() {
    if (!this.canAccept) {
      return;
    }
    this.busy = true;
    this.service.transferOwnership(this.topLevelAsbiepId, this.targetLoginId, true).subscribe(resp => {
      // The transfer is made. The server says when only the notification e-mail could not be sent.
      const warning = resp?.notificationWarning;
      this.snackBar.open(warning ? 'Transferred, but the notification e-mail was not sent: ' + warning : 'Transferred', '', {
        duration: warning ? 8000 : 3000,
      });
      // The request is done: its link cannot be used again. Nothing is lost if this fails, as the BIE has another owner now.
      this.mail.endOwnershipTransferRequest(this.token).subscribe({ error: () => {} });
      this.router.navigateByUrl('/profile_bie');
    }, _ => {
      this.busy = false;
    });
  }

  cancel() {
    this.router.navigateByUrl('/profile_bie');
  }

}
