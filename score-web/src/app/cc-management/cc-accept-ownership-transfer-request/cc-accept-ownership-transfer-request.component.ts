import { ChangeDetectionStrategy, Component, inject, OnInit } from '@angular/core';
import { WorkItemCard } from '../../common/state-dashboard/work-item-card.component';
import { ActivatedRoute, Router } from '@angular/router';
import { MatSnackBar } from '@angular/material/snack-bar';
import { OwnershipTransferRequestComponent, RequestWarning } from '../../common/ownership-transfer-request/ownership-transfer-request.component';
import { AuthService } from '../../authentication/auth.service';
import { CcListService } from '../cc-list/domain/cc-list.service';
import { MailService } from '../../common/score-mail.service';

/**
 * The page that the link of a core component ownership transfer request opens, for an ACC, an ASCCP, a BCCP and a DT. It
 * names the core component and the user who asked for it, and transfers it only when the owner accepts. The link carries only
 * the token of the request: the component and the user are what the server stored when it sent the mail, so a link that is
 * written or changed by hand names nothing.
 */
@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [OwnershipTransferRequestComponent],
  selector: 'score-cc-accept-ownership-transfer-request',
  templateUrl: 'cc-accept-ownership-transfer-request.component.html'
})
export class CcAcceptOwnershipTransferRequestComponent implements OnInit {
  private service = inject(CcListService);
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
  /** One of ACC, ASCCP, BCCP and DT. */
  ccType: string;
  manifestId: number;
  targetLoginId: string;
  cc: any;
  /** What the page shows of the core component (a card like the home page's) and of what the user cannot do; made once it is read. */
  item: WorkItemCard | undefined;
  warnings: RequestWarning[] = [];
  /** Why the request cannot be accepted, or undefined. */
  problem: string;

  ngOnInit(): void {
    const snapshot = this.route.snapshot;
    // The route says which type of page this is; the request has to agree with it.
    const typeOfRoute = String(snapshot.data['ccType'] ?? '').toUpperCase();
    const idInPath = Number(snapshot.paramMap.get('manifestId'));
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
      if (request.subjectType !== typeOfRoute || Number(request.subjectId) !== idInPath) {
        this.loading = false;
        this.refuse('invalid');
        return;
      }
      this.ccType = request.subjectType;
      this.manifestId = Number(request.subjectId);
      this.targetLoginId = request.requesterLoginId;
      this.loadCc();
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

  private loadCc(): void {
    this.service.getCoreComponent(this.ccType, this.manifestId).subscribe(cc => {
      this.loading = false;
      if (!cc) {
        this.problem = 'The requested core component is unavailable.';
        return;
      }
      this.cc = cc;
      this.item = {
        type: this.ccType === 'DT' ? 'Data Type' : this.ccType,
        title: cc.den,
        link: this.ccType === 'DT' ? '/data_type/' + this.manifestId
          : '/core_component/' + this.ccType.toLowerCase() + '/' + this.manifestId,
        state: cc.state,
        stateClass: 'cc-state',
        meta: [{ label: 'Release', value: cc.release?.releaseNum }],
        details: [{ label: 'Definition', value: cc.definition?.content ?? cc.definition, placeholder: 'No definition' }],
        updatedWhen: cc.lastUpdated?.when
      };
      this.warnings = !this.canTransfer
        ? [{ id: 'not-owner', text: 'You are not the owner of this core component, so you cannot transfer it.' }]
        : (cc.state !== 'WIP'
          ? [{ id: 'not-wip', text: `Only a core component in the 'WIP' state can be transferred, and this one is in the '${cc.state}' state.` }]
          : []);
    }, err => {
      this.loading = false;
      this.problem = (err.status === 403) ? 'You do not have access permission.' : 'Something\'s wrong.';
    });
  }

  /** Whether the signed-in user owns the core component, or is an administrator, who can transfer that of anybody. */
  get canTransfer(): boolean {
    if (!this.cc) {
      return false;
    }
    return this.auth.isAdmin() ||
      this.cc.owner?.loginId?.toLowerCase() === this.auth.getUserToken()?.username?.toLowerCase();
  }

  /** The server transfers a core component only in the 'WIP' state. */
  get canAccept(): boolean {
    return !this.problem && !this.busy && this.canTransfer && this.cc?.state === 'WIP';
  }

  accept() {
    if (!this.canAccept) {
      return;
    }
    this.busy = true;
    this.service.transferOwnership(this.ccType, this.manifestId, this.targetLoginId, true).subscribe(resp => {
      // The transfer is made. The server says when only the notification e-mail could not be sent.
      const warning = resp?.notificationWarning;
      this.snackBar.open(warning ? 'Transferred, but the notification e-mail was not sent: ' + warning : 'Transferred', '', {
        duration: warning ? 8000 : 3000,
      });
      // The request is done: its link cannot be used again. Nothing is lost if this fails, as the component has another owner now.
      this.mail.endOwnershipTransferRequest(this.token).subscribe({ error: () => {} });
      this.router.navigateByUrl(this.listUrl);
    }, _ => {
      this.busy = false;
    });
  }

  cancel() {
    this.router.navigateByUrl(this.listUrl);
  }

  private get listUrl(): string {
    return this.ccType === 'DT' ? '/data_type' : '/core_component';
  }

}
