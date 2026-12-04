import { ChangeDetectionStrategy, Component, inject, OnInit } from '@angular/core';
import { WorkItemCard } from '../../../common/state-dashboard/work-item-card.component';
import { ActivatedRoute, Router } from '@angular/router';
import { MatSnackBar } from '@angular/material/snack-bar';
import { OwnershipTransferRequestComponent, RequestWarning } from '../../../common/ownership-transfer-request/ownership-transfer-request.component';
import { AuthService } from '../../../authentication/auth.service';
import { MailService } from '../../../common/score-mail.service';
import { BiePackageService } from '../domain/bie-package.service';
import { BiePackageDetails } from '../domain/bie-package';

/**
 * The page that the link of a BIE Package ownership transfer request opens. It names the BIE Package and the user who
 * asked for it, and transfers the BIE Package only when the owner accepts. The link carries only the token of the request:
 * the BIE Package and the user are what the server stored when it sent the mail, so a link that is written or changed by
 * hand names nothing.
 */
@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [OwnershipTransferRequestComponent],
  selector: 'score-bie-package-accept-ownership-transfer-request',
  templateUrl: 'bie-package-accept-ownership-transfer-request.component.html'
})
export class BiePackageAcceptOwnershipTransferRequestComponent implements OnInit {
  private service = inject(BiePackageService);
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
  biePackageId: number;
  targetLoginId: string;
  biePackage: BiePackageDetails;
  /** What the page shows of the BIE Package (a card like the home page's) and of what the user cannot do; made once it is read. */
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
      if (request.subjectType !== 'BIE_PACKAGE' || Number(request.subjectId) !== idInPath) {
        this.loading = false;
        this.refuse('invalid');
        return;
      }
      this.biePackageId = Number(request.subjectId);
      this.targetLoginId = request.requesterLoginId;
      this.loadBiePackage();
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

  private loadBiePackage(): void {
    this.service.get(this.biePackageId).subscribe(biePackage => {
      this.loading = false;
      if (!biePackage) {
        this.problem = 'The requested BIE Package is unavailable.';
        return;
      }
      this.biePackage = biePackage;
      this.item = {
        type: 'BIE Package',
        title: biePackage.name,
        link: '/bie_package/' + biePackage.biePackageId,
        state: biePackage.state,
        stateClass: 'bie-state',
        // A BIE Package can have BIEs of several branches, as the list of BIE Packages shows in its Branch column.
        meta: [{ label: 'Branch', value: (biePackage.releases ?? []).map(release => release.releaseNum).join(', ') }],
        details: [
          { label: 'Version ID', value: biePackage.versionId },
          { label: 'Version name', value: biePackage.versionName },
          { label: 'Description', value: biePackage.description, placeholder: 'No description' }
        ],
        updatedWhen: biePackage.lastUpdated?.when
      };
      this.warnings = !this.canTransfer
        ? [{ id: 'not-owner', text: 'You are not the owner of this BIE Package, so you cannot transfer it.' }]
        : (!this.inTransferableState
          ? [{ id: 'not-wip', text: `Only a BIE Package in the 'WIP' state can be transferred, and this one is in the '${biePackage.state}' state.` }]
          : []);
    }, err => {
      this.loading = false;
      this.problem = (err.status === 403) ? 'You do not have access permission.' : 'Something\'s wrong.';
    });
  }

  /** Whether the signed-in user owns the BIE Package, or is an administrator, who can transfer the BIE Package of anybody. */
  get canTransfer(): boolean {
    if (!this.biePackage) {
      return false;
    }
    return this.auth.isAdmin() ||
      this.biePackage.owner?.loginId?.toLowerCase() === this.auth.getUserToken()?.username?.toLowerCase();
  }

  /** The owner can transfer a BIE Package only in the 'WIP' state; an administrator can in any state. */
  get inTransferableState(): boolean {
    return this.auth.isAdmin() || this.biePackage?.state === 'WIP';
  }

  get canAccept(): boolean {
    return !this.problem && !this.busy && this.canTransfer && this.inTransferableState;
  }

  accept() {
    if (!this.canAccept) {
      return;
    }
    this.busy = true;
    this.service.transferOwnership(this.biePackageId, this.targetLoginId, true).subscribe(resp => {
      // The transfer is made. The server says when only the notification e-mail could not be sent.
      const warning = resp?.notificationWarning;
      this.snackBar.open(warning ? 'Transferred, but the notification e-mail was not sent: ' + warning : 'Transferred', '', {
        duration: warning ? 8000 : 3000,
      });
      // The request is done: its link cannot be used again. Nothing is lost if this fails, as the BIE Package has another owner now.
      this.mail.endOwnershipTransferRequest(this.token).subscribe({ error: () => {} });
      this.router.navigateByUrl('/bie_package');
    }, _ => {
      this.busy = false;
    });
  }

  cancel() {
    this.router.navigateByUrl('/bie_package');
  }

}
