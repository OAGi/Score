import { ReleaseAssignComponent } from './release-assign/release-assign.component';
import { ReleaseDetailComponent } from './release-detail/release-detail.component';
import { ReleaseListComponent } from './release-list/release-list.component';
import { Routes } from '@angular/router';

import { AuthService } from '../authentication/auth.service';
import { canActivateUser, ONLY_DEVELOPERS } from '../authentication/can-activate-user';
import { ReleaseCreateComponent } from './release-create/release-create.component';

/** A user who may not create or assign a release goes to the release list. */
const developer = canActivateUser(ONLY_DEVELOPERS, '/release');

export const RELEASE_MANAGEMENT_ROUTES: Routes = [
  {
    path: 'release',
    children: [
      {
        path: '',
        component: ReleaseListComponent,
        canActivate: [AuthService],
        title: 'Release'
      }, {
        path: 'create',
        component: ReleaseCreateComponent,
        canActivate: [AuthService, developer],
        title: 'Create Release'
      }, {
        path: ':id',
        title: 'Release',
        children: [{
          path: '',
          component: ReleaseDetailComponent,
          canActivate: [AuthService],
          title: 'Release'
        }, {
          path: 'assign',
          component: ReleaseAssignComponent,
          canActivate: [AuthService, developer],
          title: 'Assign Release'
        }]
      }
    ]
  }
];
