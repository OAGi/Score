import {Injectable, inject} from '@angular/core';
import {HttpClient} from '@angular/common/http';
import {Observable} from 'rxjs';

/**
 * The mails the server sends for the web application. The server decides who gets a mail and what links and names it
 * holds; the web application only says which BIE the mail is about.
 */
@Injectable()
export class MailService {
  private http = inject(HttpClient);

  /** Asks the owner of the BIE to transfer it to the signed-in user. */
  requestBieOwnershipTransfer(topLevelAsbiepId: number): Observable<any> {
    return this.http.post<any>('/api/mail/bie-ownership-transfer-request', {topLevelAsbiepId});
  }

  /** Sends a test mail to the signed-in administrator. */
  sendTestMail(): Observable<any> {
    return this.http.post<any>('/api/mail/test', {});
  }

}
