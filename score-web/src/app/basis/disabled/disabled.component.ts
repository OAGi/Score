import { HttpClient } from '@angular/common/http';
import { Component, Injectable, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import { catchError, map } from 'rxjs/operators';
import { environment } from '../../../environments/environment';
import { AuthService } from '../../authentication/auth.service';
import { ActivatedRouteSnapshot, CanActivate, Router, RouterStateSnapshot, UrlTree } from '@angular/router';
import { Observable, of } from 'rxjs';
import { UserToken } from '../../authentication/domain/auth';
import { AuthShellComponent } from '../auth-shell/auth-shell.component';

@Injectable({ providedIn: 'root' })
export class DisabledActivate implements CanActivate {
  private auth = inject(AuthService);
  private router = inject(Router);
  private http = inject(HttpClient);


  canActivate(route: ActivatedRouteSnapshot, state: RouterStateSnapshot):
    Observable<boolean | UrlTree> | Promise<boolean | UrlTree> | boolean | UrlTree {
    return this.http.get<UserToken>('/api/' + environment.statePath).pipe(
      map(res => {
        if (!!res) {
          this.auth.storeUserInfo(res);
          const enabled = res.enabled;
          if (!enabled) {
            return true;
          } else {
            return this.router.parseUrl('/');
          }
        } else {
          this.auth.logout();
          return false;
        }
      }),
      catchError(() => {
        this.auth.redirectToLogin();
        return of(false);
      })
    );
  }
}

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [AuthShellComponent],
  selector: 'score-disabled',
  styleUrl: './disabled.component.css',
  templateUrl: './disabled.component.html'
})
export class DisabledComponent implements OnInit {
  auth = inject(AuthService);


  ngOnInit(): void {
  }

}
