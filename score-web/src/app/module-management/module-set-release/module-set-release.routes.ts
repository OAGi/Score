import { Routes } from '@angular/router';
import { AuthService } from '../../authentication/auth.service';

import { ModuleSetReleaseAssignComponent } from './module-set-release-assign/module-set-release-assign.component';
import { ModuleSetReleaseCreateComponent } from './module-set-release-create/module-set-release-create.component';
import { ModuleSetReleaseDetailComponent } from './module-set-release-detail/module-set-release-detail.component';
import { ModuleSetReleaseListComponent } from './module-set-release-list/module-set-release-list.component';

export const MODULE_SET_RELEASE_ROUTES: Routes = [
  {
    path: 'module_management/module_set_release',
    children: [
      {
        path: '',
        component: ModuleSetReleaseListComponent,
        canActivate: [AuthService],
        title: 'Module Set Release'
      },
      {
        path: 'create',
        component: ModuleSetReleaseCreateComponent,
        canActivate: [AuthService],
        title: 'Create Module Set Release'
      },
      {
        path: ':moduleSetReleaseId',
        component: ModuleSetReleaseDetailComponent,
        canActivate: [AuthService],
        title: 'Module Set Release'
      }, {
        path: ':moduleSetReleaseId/assign',
        component: ModuleSetReleaseAssignComponent,
        canActivate: [AuthService],
        title: 'Assign Module Set Release'
      }
    ]
  }
];
