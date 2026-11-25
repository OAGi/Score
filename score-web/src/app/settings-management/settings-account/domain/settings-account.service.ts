import { Injectable, inject } from '@angular/core';
import {HttpClient} from '@angular/common/http';
import {Observable} from 'rxjs';

@Injectable({providedIn: 'root'})
export class SettingsAccountService {
  private http = inject(HttpClient);


  updatePersonalInfo(personalInfo: any, parameters: any): Observable<any> {
    return this.http.put('/api/accounts/email', {
      email: personalInfo.email,
      parameters
    });
  }

  resendEmailValidationRequest(personalInfo: any, parameters: any): Observable<any> {
    return this.http.post('/api/accounts/resend-email-validation-request', {
      email: personalInfo.email,
      parameters
    });
  }

  updatePassword(oldPassword: string, newPassword: string): Observable<any> {
    return this.http.put('/api/accounts/password', {
      oldPassword,
      newPassword
    });
  }

}
