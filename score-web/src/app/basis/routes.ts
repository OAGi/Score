import { Routes, UrlMatcher } from '@angular/router';
import { DisabledActivate, DisabledComponent } from './disabled/disabled.component';

import { LogoutComponent } from './logout/logout.component';
import { JoinComponent } from './join/join.component';
import { NotFoundComponent } from './not-found/not-found.component';
import { AuthService } from '../authentication/auth.service';
import { environment } from '../../environments/environment';
import { PendingActivate, PendingComponent } from './pending/pending.component';
import { AboutComponent } from './about/about.component';
import { ServiceUnavailableComponent } from './service-unavailable/service-unavailable.component';
import { RequestUnavailableComponent } from './request-unavailable/request-unavailable.component';

/**
 * Matches (without consuming) any URL whose first segment is one of the given names, so a lazy feature module
 * that declares its own absolute-looking paths (e.g. 'profile_bie', 'profile_bie/express') can be loaded on demand.
 */
export function firstSegmentMatcher(...names: string[]): UrlMatcher {
  return (segments) => segments.length > 0 && names.includes(segments[0].path) ? { consumed: [] } : null;
}

export const SCORE_WEBAPP_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () => import('./homepage/homepage.component').then(m => m.HomepageComponent),
    pathMatch: 'full',
    canActivate: [AuthService]
  },
  {
    path: environment.loginPath,
    loadComponent: () => import('./login/login.component').then(m => m.LoginComponent),
    title: 'Login'
  },
  {
    path: environment.logoutPath,
    component: LogoutComponent,
    title: 'Logout'
  },
  {
    path: 'pending',
    component: PendingComponent,
    canActivate: [PendingActivate],
    title: 'Pending'
  },
  {
    path: 'disabled',
    component: DisabledComponent,
    canActivate: [DisabledActivate],
    title: 'Disabled'
  },
  {
    path: 'service-unavailable',
    component: ServiceUnavailableComponent,
    title: 'Service Unavailable',
    data: { fullScreen: true }
  },
  {
    path: 'request-unavailable',
    component: RequestUnavailableComponent,
    title: 'Request Not Available',
    data: { fullScreen: true }
  },
  {
    path: 'join',
    component: JoinComponent,
    title: 'Join'
  },
  {
    path: 'business_term_management',
    loadChildren: () => import('../business-term-management/business-term-management.routes').then(m => m.BUSINESS_TERM_MANAGEMENT_ROUTES)
  },
  {
    matcher: firstSegmentMatcher('profile_bie', 'bie_package'),
    loadChildren: () => import('../bie-management/bie-management.routes').then(m => m.BIE_MANAGEMENT_ROUTES)
  },
  {
    matcher: firstSegmentMatcher('core_component', 'data_type'),
    loadChildren: () => import('../cc-management/cc-management.routes').then(m => m.CC_MANAGEMENT_ROUTES)
  },
  {
    matcher: firstSegmentMatcher('account', 'tenant'),
    loadChildren: () => import('../account-management/account-management.routes').then(m => m.ACCOUNT_MANAGEMENT_ROUTES)
  },
  {
    matcher: firstSegmentMatcher('settings'),
    loadChildren: () => import('../settings-management/settings-management.routes').then(m => m.SETTINGS_MANAGEMENT_ROUTES)
  },
  {
    matcher: firstSegmentMatcher('context_management'),
    loadChildren: () => import('../context-management/context-management.routes').then(m => m.CONTEXT_MANAGEMENT_ROUTES)
  },
  {
    matcher: firstSegmentMatcher('code_list'),
    loadChildren: () => import('../code-list-management/code-list.routes').then(m => m.CODE_LIST_ROUTES)
  },
  {
    matcher: firstSegmentMatcher('agency_id_list'),
    loadChildren: () => import('../agency-id-list-management/agency-id-list.routes').then(m => m.AGENCY_ID_LIST_ROUTES)
  },
  {
    matcher: firstSegmentMatcher('log'),
    loadChildren: () => import('../log-management/log-management.routes').then(m => m.LOG_MANAGEMENT_ROUTES)
  },
  {
    matcher: firstSegmentMatcher('namespace'),
    loadChildren: () => import('../namespace-management/namespace-management.routes').then(m => m.NAMESPACE_MANAGEMENT_ROUTES)
  },
  {
    matcher: firstSegmentMatcher('release'),
    loadChildren: () => import('../release-management/release-management.routes').then(m => m.RELEASE_MANAGEMENT_ROUTES)
  },
  {
    matcher: firstSegmentMatcher('module_management'),
    loadChildren: () => import('../module-management/module-management.routes').then(m => m.MODULE_MANAGEMENT_ROUTES)
  },
  {
    matcher: firstSegmentMatcher('library'),
    loadChildren: () => import('../library-management/library-management.routes').then(m => m.LIBRARY_MANAGEMENT_ROUTES)
  },
  {
    matcher: firstSegmentMatcher('message'),
    loadChildren: () => import('../message-management/message-management.routes').then(m => m.MESSAGE_MANAGEMENT_ROUTES)
  },
  {
    path: 'integration/github/callback',
    loadComponent: () => import('./github-callback/github-callback.component').then(m => m.GithubCallbackComponent),
    canActivate: [AuthService],
    title: 'GitHub Connection'
  },
  {
    path: 'about',
    children: [
      {
        path: '',
        component: AboutComponent,
        canActivate: [AuthService],
        title: 'About'
      },
    ]
  },
  {
    path: '**',
    component: NotFoundComponent,
    title: 'Not Found',
    data: { fullScreen: true }
  }
];
