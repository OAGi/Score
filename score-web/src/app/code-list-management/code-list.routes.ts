import { CodeListListComponent } from './code-list-list/code-list-list.component';
import { Routes } from '@angular/router';
import { AuthService } from '../authentication/auth.service';

import { CodeListDetailComponent } from './code-list-detail/code-list-detail.component';
import { CodeListForDerivingComponent } from './code-list-for-deriving/code-list-for-deriving.component';

import { CodeListUpliftComponent } from './code-list-uplift/code-list-uplift.component';

export const CODE_LIST_ROUTES: Routes = [
  {
    path: 'code_list',
    children: [
      {
        path: '',
        component: CodeListListComponent,
        canActivate: [AuthService],
        title: 'Code List'
      },
      {
        path: 'create',
        children: [
          {
            path: 'from_another',
            component: CodeListForDerivingComponent,
            canActivate: [AuthService],
            title: 'Create Code List'
          }
        ],
      },
      {
        path: 'uplift',
        component: CodeListUpliftComponent,
        canActivate: [AuthService],
        title: 'Uplift Code List'
      },
      {
        path: ':manifestId',
        component: CodeListDetailComponent,
        canActivate: [AuthService],
        title: 'Code List'
      }
    ]
  }
];
