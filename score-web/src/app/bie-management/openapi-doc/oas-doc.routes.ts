import { Routes } from '@angular/router';

import { OasDocCreateComponent } from './oas-doc-create/oas-doc-create.component';
import { OasDocListComponent } from './oas-doc-list/oas-doc-list.component';
import { OasDocDetailComponent } from './oas-doc-detail/oas-doc-detail.component';

import { AuthService } from '../../authentication/auth.service';
import { canActivateUser, NOT_DEVELOPERS_OPENAPI } from '../../authentication/can-activate-user';

/** A user who may not use OpenAPI Documents goes to the Express BIE page that links them. */
const endUser = canActivateUser(NOT_DEVELOPERS_OPENAPI, '/profile_bie/express');

export const OAS_DOC_ROUTES: Routes = [
  {
    path: '',
    children: [
      {
        path: '',
        component: OasDocListComponent,
        canActivate: [AuthService, endUser],
        title: 'OpenAPI Document'
      },
      {
        path: 'create',
        children: [
          {
            path: '',
            component: OasDocCreateComponent,
            canActivate: [AuthService, endUser],
            title: 'Create OpenAPI Document'
          }
        ]
      },
      {
        path: ':id',
        title: 'OpenAPI Document',
        children: [
          {
            path: '',
            component: OasDocDetailComponent,
            canActivate: [AuthService, endUser],
          }
        ]
      },
    ]
  }
];
