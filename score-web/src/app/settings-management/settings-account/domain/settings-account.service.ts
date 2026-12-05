import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';

@Injectable({ providedIn: 'root' })
export class SettingsAccountService {
  private http = inject(HttpClient);


  updatePersonalInfo(personalInfo: any): Observable<any> {
    return this.http.put('/api/accounts/email', {
      email: personalInfo.email
    });
  }

  resendEmailValidationRequest(personalInfo: any): Observable<any> {
    return this.http.post('/api/accounts/resend-email-validation-request', {
      email: personalInfo.email
    });
  }

  updatePassword(oldPassword: string, newPassword: string): Observable<any> {
    return this.http.put('/api/accounts/password', {
      oldPassword,
      newPassword
    });
  }

}
