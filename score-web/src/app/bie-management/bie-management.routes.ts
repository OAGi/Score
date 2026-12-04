import { BIE_EXPRESS_ROUTES } from './bie-express/bie-express.routes';
import { BIE_PACKAGE_ROUTES } from './bie-package/bie-package.routes';

import { Routes } from '@angular/router';

import { AuthService } from '../authentication/auth.service';

/** The OpenAPI Documents are opened less than the BIEs: their screens, and the JSON editor, come when they are first opened. */

const OWN_ROUTES: Routes = [
  // before 'profile_bie', whose ':id' takes any other path
  {
    path: 'profile_bie/express/oas_doc',
    loadChildren: () => import('./openapi-doc/oas-doc.routes').then(m => m.OAS_DOC_ROUTES)
  },
  {
    path: 'profile_bie',
    children: [
      {
        path: '',
        loadComponent: () => import('./bie-list/bie-list.component').then(m => m.BieListComponent),
        canActivate: [AuthService],
        title: 'BIE'
      },
      {
        path: 'create',
        children: [
          {
            path: '',
            loadComponent: () => import('./bie-create/bie-create-biz-ctx.component').then(m => m.BieCreateBizCtxComponent),
            canActivate: [AuthService],
            title: 'Create BIE'
          },
          {
            path: 'asccp',
            loadComponent: () => import('./bie-create/bie-create-asccp.component').then(m => m.BieCreateAsccpComponent),
            canActivate: [AuthService],
            title: 'Create BIE'
          }
        ]
      },
      {
        path: 'copy',
        children: [
          {
            path: '',
            loadComponent: () => import('./bie-copy/bie-copy-biz-ctx.component').then(m => m.BieCopyBizCtxComponent),
            canActivate: [AuthService],
            title: 'Copy BIE'
          },
          {
            path: 'bie',
            loadComponent: () => import('./bie-copy/bie-copy-profile-bie.component').then(m => m.BieCopyProfileBieComponent),
            canActivate: [AuthService],
            title: 'Copy BIE'
          }
        ]
      },
      {
        path: 'uplift',
        loadChildren: () => import('./bie-uplift/bie-uplift.routes').then(m => m.BIE_UPLIFT_ROUTES)
      },
      {
        path: 'report',
        children: [
          {
            path: '',
            loadComponent: () => import('./bie-report/bie-report.component').then(m => m.BieReportComponent),
            canActivate: [AuthService],
            title: 'BIE Reuse Report'
          }
        ]
      },
      {
        path: ':id',
        title: 'BIE',
        children: [
          {
            path: 'accept-ownership-transfer-request',
            loadComponent: () => import('./bie-accept-ownership-transfer-request/bie-accept-ownership-transfer-request.component').then(m => m.BieAcceptOwnershipTransferRequestComponent),
            canActivate: [AuthService],
            title: 'BIE'
          },
          {
            path: '**',
            loadComponent: () => import('./bie-edit/bie-edit.component').then(m => m.BieEditComponent),
            canActivate: [AuthService],
            title: 'BIE'
          }
        ]
      }
    ]
  }
];

export const BIE_MANAGEMENT_ROUTES: Routes = [...BIE_EXPRESS_ROUTES, ...BIE_PACKAGE_ROUTES, ...OWN_ROUTES];
