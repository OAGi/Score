import { Routes } from '@angular/router';

import { AuthService } from '../authentication/auth.service';
import { BUSINESS_TERM_USERS, canActivateUser } from '../authentication/can-activate-user';
import { BusinessTermListComponent } from './business-term-list/business-term-list.component';
import { BusinessTermCreateComponent } from './business-term-create/business-term-create.component';

import { BusinessTermDetailComponent } from './business-term-detail/business-term-detail.component';
import { AssignedBusinessTermListComponent } from './assigned-business-term-list/assigned-business-term-list.component';
import { AssignBusinessTermBtComponent } from './assign-business-term/assign-business-term-bt.component';
import { AssignBusinessTermBieComponent } from './assign-business-term/assign-business-term-bie.component';
import { AssignedBusinessTermDetailComponent } from './assigned-business-term-detail/assigned-business-term-detail.component';

const businessTermUser = canActivateUser(BUSINESS_TERM_USERS);

export const BUSINESS_TERM_MANAGEMENT_ROUTES: Routes = [
  {
    path: '',
    children: [
      {
        path: 'business_term',
        component: BusinessTermListComponent,
        canActivate: [AuthService, businessTermUser],
        title: 'Business Term'
      },
      {
        path: 'business_term/create',
        component: BusinessTermCreateComponent,
        canActivate: [AuthService, businessTermUser],
        title: 'Create Business Term'
      },
      {
        path: 'business_term/:id',
        component: BusinessTermDetailComponent,
        canActivate: [AuthService, businessTermUser],
        title: 'Business Term'
      },
      {
        path: 'assign_business_term',
        children: [
          {
            path: '',
            component: AssignedBusinessTermListComponent,
            canActivate: [AuthService, businessTermUser],
            title: 'Assign Business Term'
          },
          {
            path: 'details/:id',
            component: AssignedBusinessTermDetailComponent,
            canActivate: [AuthService, businessTermUser],
            title: 'Assign Business Term'
          },
          {
            path: 'create',
            children: [
              {
                path: '',
                component: AssignBusinessTermBieComponent,
                canActivate: [AuthService, businessTermUser],
                title: 'Assign Business Term'
              },
              {
                path: 'bt',
                component: AssignBusinessTermBtComponent,
                canActivate: [AuthService, businessTermUser],
                title: 'Assign Business Term'
              }
            ]
          }
        ]
      }
    ]
  }
];
