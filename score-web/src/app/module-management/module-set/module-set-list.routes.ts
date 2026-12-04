import { Routes } from '@angular/router';
import { AuthService } from '../../authentication/auth.service';

import { ModuleSetCreateComponent } from './module-set-create/module-set-create.component';

import { ModuleSetEditComponent } from './module-set-edit/module-set-edit.component';
import { ModuleSetListComponent } from './module-set-list/module-set-list.component';

export const MODULE_SET_LIST_ROUTES: Routes = [
  {
    path: 'module_management/module_set',
    children: [
      {
        path: '',
        component: ModuleSetListComponent,
        canActivate: [AuthService],
        title: 'Module Set'
      },
      {
        path: 'create',
        component: ModuleSetCreateComponent,
        canActivate: [AuthService],
        title: 'Create Module Set'
      },
      {
        path: ':moduleSetId',
        component: ModuleSetEditComponent,
        canActivate: [AuthService],
        title: 'Module Set'
      }
    ]
  }
];
