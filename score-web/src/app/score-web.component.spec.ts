import { TestBed } from '@angular/core/testing';
import { HttpClient } from '@angular/common/http';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot } from '@angular/router';
import { MatSnackBar } from '@angular/material/snack-bar';
import { firstValueFrom, Observable, throwError } from 'rxjs';
import { vi } from 'vitest';
import { ScoreWebComponent } from './score-web.component';
import { AuthService } from './authentication/auth.service';
import { UserToken } from './authentication/domain/auth';
import { DisabledActivate } from './basis/disabled/disabled.component';
import { PendingActivate } from './basis/pending/pending.component';

describe('ScoreWebComponent auth transition', () => {
  let authenticated: boolean;
  let token: UserToken;
  let auth: any;
  let router: any;
  let snackBar: any;
  let component: ScoreWebComponent;

  beforeEach(() => {
    authenticated = true;
    token = new UserToken();
    auth = {
      isAuthenticated: () => authenticated,
      isLogoutInProgress: () => false,
      getUserToken: () => token,
      redirectToLogin: vi.fn(),
      logout: vi.fn(),
      storeUserInfo: vi.fn(),
    };
    router = {
      url: '/profile_bie',
      navigate: vi.fn(),
      parseUrl: vi.fn((u: string) => u),
    };
    snackBar = { open: vi.fn() };

    TestBed.configureTestingModule({
      providers: [
        { provide: AuthService, useValue: auth },
        { provide: Router, useValue: router },
        { provide: MatSnackBar, useValue: snackBar },
      ]
    });

    component = TestBed.runInInjectionContext(() => new ScoreWebComponent());
    (component as any).wasAuthenticated = true;
  });

  it('redirects to login when localStorage is cleared and getUserToken returns fallback UserToken', () => {
    authenticated = false;
    token = new UserToken();

    component.ngDoCheck();

    expect(router.navigate).not.toHaveBeenCalledWith(['/disabled']);
    expect(snackBar.open).toHaveBeenCalledWith('Authentication required', '', { duration: 3000 });
    expect(auth.redirectToLogin).toHaveBeenCalledWith('/profile_bie');
  });

  it('navigates to /disabled when a signed-in user token becomes disabled', () => {
    authenticated = false;
    token = Object.assign(new UserToken(), { username: 'alice', authentication: 'basic', enabled: false });

    component.ngDoCheck();

    expect(router.navigate).toHaveBeenCalledWith(['/disabled']);
    expect(auth.redirectToLogin).not.toHaveBeenCalled();
  });
});

describe('DisabledActivate and PendingActivate on 401', () => {
  it('redirects to login when /api/state fails with 401', async () => {
    const auth = { redirectToLogin: vi.fn(), logout: vi.fn(), storeUserInfo: vi.fn() };
    const router = { parseUrl: vi.fn((u: string) => u) };
    const http = { get: vi.fn(() => throwError(() => ({ status: 401 }))) };

    TestBed.configureTestingModule({
      providers: [
        { provide: AuthService, useValue: auth },
        { provide: Router, useValue: router },
        { provide: HttpClient, useValue: http },
      ]
    });

    const disabledGuard = TestBed.inject(DisabledActivate);
    const pendingGuard = TestBed.inject(PendingActivate);
    const route = {} as ActivatedRouteSnapshot;
    const state = { url: '/disabled' } as RouterStateSnapshot;

    expect(await firstValueFrom(disabledGuard.canActivate(route, state) as Observable<any>)).toBe(false);
    expect(await firstValueFrom(pendingGuard.canActivate(route, state) as Observable<any>)).toBe(false);
    expect(auth.redirectToLogin).toHaveBeenCalledTimes(2);
  });
});
