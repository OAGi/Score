import { Routes } from '@angular/router';
import { AuthService } from '../../authentication/auth.service';

import { BusinessContextListComponent } from './business-context-list/business-context-list.component';
import { BusinessContextCreateComponent } from './business-context-create/business-context-create.component';
import { BusinessContextDetailComponent } from './business-context-detail/business-context-detail.component';

export const BUSINESS_CONTEXT_ROUTES: Routes = [
  {
    path: 'context_management',
    children: [
      {
        path: 'business_context',
        component: BusinessContextListComponent,
        canActivate: [AuthService],
        title: 'Business Context'
      },
      {
        path: 'business_context/create',
        component: BusinessContextCreateComponent,
        canActivate: [AuthService],
        title: 'Create Business Context'
      },
      {
        path: 'business_context/:id',
        component: BusinessContextDetailComponent,
        canActivate: [AuthService],
        title: 'Business Context'
      }
    ]
  }
];
