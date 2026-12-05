import { inject, Injector } from '@angular/core';
import { ActivatedRouteSnapshot, CanActivateFn, Router } from '@angular/router';
import { MatSnackBar } from '@angular/material/snack-bar';
import { catchError, map } from 'rxjs/operators';
import { of } from 'rxjs';
import { AuthService } from './auth.service';
import { UserToken } from './domain/auth';
import { ROLE } from './domain/role';
import { RxStompService } from '../common/score-rx-stomp';
import { environment } from '../../environments/environment';

/**
 * What a page asks of the signed-in user: why the page is not available to the user, as the end of "<page> is …",
 * or nothing when the user may open it.
 */
export type AccessRule = (token: UserToken) => string | undefined;

export const hasRole = (role: string, unavailable: string): AccessRule =>
  token => token.roles.includes(role) ? undefined : unavailable;

export const lacksRole = (role: string, unavailable: string): AccessRule =>
  token => token.roles.includes(role) ? unavailable : undefined;

/** The first reason among the rules. */
export const allOf = (...rules: AccessRule[]): AccessRule =>
  token => rules.map(rule => rule(token)).find(reason => reason !== undefined);

export const ONLY_ADMINISTRATORS = hasRole(ROLE.ADMIN, 'available only to administrators');
export const ONLY_DEVELOPERS = hasRole(ROLE.DEVELOPER, 'available only to developers');
export const MULTI_TENANT_ON: AccessRule =
  token => token.tenant?.enabled ? undefined : 'not available because multi-tenant mode is not enabled';
/** The menu hides Business Term management from developers, and the server refuses them. */
export const BUSINESS_TERM_USERS = allOf(
  token => token.businessTerm?.enabled ? undefined : 'not available because Business Term management is not enabled',
  lacksRole(ROLE.DEVELOPER, 'not available to developer-role users'));
/** The menu hides OpenAPI Documents from developers. */
export const NOT_DEVELOPERS_OPENAPI =
  lacksRole(ROLE.DEVELOPER, 'not available to developer-role users');

/**
 * The title that the route of the page is configured with (the nearest one, as an empty-path child of a titled route
 * has none of its own). `ActivatedRouteSnapshot.title` is not set yet when a guard runs.
 */
function pageTitle(route: ActivatedRouteSnapshot): string | undefined {
  return [...route.pathFromRoot].reverse()
    .map(r => r.routeConfig?.title)
    .find((title): title is string => typeof title === 'string');
}

/**
 * The guard of a page for signed-in users, optionally with something more asked of them (the rule).
 *
 * - Not signed in: goes to the sign-in page, which brings the user back to the page afterwards.
 * - Signed in but not allowed: stays signed in, is told in a snack bar which page is not available and why (the
 *   page is named by the title of its route), and goes to `redirectTo`, which is a page of the same area that the
 *   user may open.
 *
 * A user who is let in gets the WebSocket opened (`AuthService.canActivate` does it for the pages that list it, but
 * the pages that are guarded only by this function, such as Account, Tenant and Settings, never reached it, so a page
 * loaded directly had no live notifications). Opening it again is harmless.
 *
 * The stored token is only a copy of what the session says (the sign-in response lacks some of its fields, and a
 * setting may have changed since), so a refusal is checked once more against a token read from the session.
 */
export function canActivateUser(rule: AccessRule = () => undefined, redirectTo = '/'): CanActivateFn {
  return (route, state) => {
    const auth = inject(AuthService);
    const router = inject(Router);
    const snackBar = inject(MatSnackBar);
    const injector = inject(Injector);
    // The handshake needs the session, so the connection is opened only for a user who is let in.
    const letIn = () => {
      injector.get(RxStompService).activate();
      return true;
    };

    const verdict = () => auth.isAuthenticated()
      ? { signedIn: true, reason: rule(auth.getUserToken()) }
      : { signedIn: false, reason: undefined };

    const stored = verdict();
    if (stored.signedIn && !stored.reason) {
      return letIn();
    }

    return auth.reloadUserToken().pipe(
      map(res => {
        if (res) {
          const roles = res.roles || [];
          if (roles.includes('pending')) {
            return router.parseUrl('/pending');
          }
          if (roles.includes('reject')) {
            auth.logout(state.url);
            return false;
          }
          if (res.enabled === false) {
            return router.parseUrl('/disabled');
          }
        }
        const fresh = verdict();
        if (!fresh.signedIn) {
          auth.logout(state.url);
          return false;
        }
        if (!fresh.reason) {
          return letIn();
        }
        snackBar.open(`${pageTitle(route) ? `'${pageTitle(route)}'` : 'This page'} is ${fresh.reason}.`, '', { duration: 3000 });
        return router.parseUrl(redirectTo);
      }),
      catchError(err => {
        if (auth.isServiceUnavailableFailure?.(err, '/api/' + environment.statePath)) {
          return of(router.createUrlTree(['/service-unavailable'], {
            queryParams: auth.serviceUnavailableQueryParams(err)
          }));
        }
        auth.logout(state.url);
        return of(false);
      }));
  };
}
