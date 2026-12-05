import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpContext } from '@angular/common/http';
import { SUPPRESS_ERROR_ALERT } from '../authentication/auth.service';
import { Observable } from 'rxjs';

/**
 * An ownership transfer request, as the server stored it when it sent the mail. The link of the mail carries only the token.
 *
 * @property status PENDING while the owner can answer; ANSWERED once it was accepted; OWNER_CHANGED when the subject has another
 * owner now. The server tells only the owner it was sent to, or an administrator.
 * @property subjectType one of BIE, BIE_PACKAGE, ACC, ASCCP, BCCP and DT
 * @property subjectId the ID of the BIE or the BIE Package, or the manifest ID of the core component
 */
export interface OwnershipTransferRequest {
  status: 'PENDING' | 'ANSWERED' | 'OWNER_CHANGED';
  subjectType: string;
  subjectId: number;
  requesterLoginId: string;
  ownerLoginId: string;
}

/**
 * The mails the server sends for the web application. The server decides who gets a mail and what links and names it
 * holds; the web application only says which BIE, BIE Package or core component the mail is about.
 */
@Injectable()
export class MailService {
  private http = inject(HttpClient);

  /** Asks the owner of the BIE to transfer it to the signed-in user. */
  requestBieOwnershipTransfer(topLevelAsbiepId: number): Observable<any> {
    return this.http.post<any>('/api/mail/bie-ownership-transfer-request', { topLevelAsbiepId });
  }

  /** Asks the owner of the BIE Package to transfer it to the signed-in user. */
  requestBiePackageOwnershipTransfer(biePackageId: number): Observable<any> {
    return this.http.post<any>('/api/mail/bie-package-ownership-transfer-request', { biePackageId });
  }

  /** Asks the owner of the core component (an ACC, an ASCCP, a BCCP or a DT) to transfer it to the signed-in user. */
  requestCcOwnershipTransfer(ccType: string, manifestId: number): Observable<any> {
    return this.http.post<any>('/api/mail/cc-ownership-transfer-request', { ccType: ccType.toUpperCase(), manifestId });
  }

  /** The request that the link of a mail stands for. The server answers only the owner it was sent to, or an administrator. */
  getOwnershipTransferRequest(token: string): Observable<OwnershipTransferRequest> {
    // The page of the link shows the refusal itself, as a screen of its own: no alert besides it.
    return this.http.get<OwnershipTransferRequest>('/api/mail/ownership-transfer-requests/' + encodeURIComponent(token),
      { context: new HttpContext().set(SUPPRESS_ERROR_ALERT, true) });
  }

  /** Ends the request once it is done, so its link cannot be used again. */
  endOwnershipTransferRequest(token: string): Observable<void> {
    return this.http.delete<void>('/api/mail/ownership-transfer-requests/' + encodeURIComponent(token));
  }

  /** Sends a test mail to the signed-in administrator. */
  sendTestMail(): Observable<any> {
    return this.http.post<any>('/api/mail/test', {});
  }

}
