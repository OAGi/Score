import { NamespaceListComponent } from './namespace-list/namespace-list.component';
import { NamespaceCreateComponent } from './namespace-create/namespace-create.component';
import { NamespaceDetailComponent } from './namespace-detail/namespace-detail.component';
import { Routes } from '@angular/router';

import { AuthService } from '../authentication/auth.service';

export const NAMESPACE_MANAGEMENT_ROUTES: Routes = [
  {
    path: 'namespace',
    children: [
      {
        path: '',
        component: NamespaceListComponent,
        canActivate: [AuthService],
        title: 'Namespace'
      },
      {
        path: 'create',
        component: NamespaceCreateComponent,
        canActivate: [AuthService],
        title: 'Create Namespace'
      },
      {
        path: ':id',
        component: NamespaceDetailComponent,
        canActivate: [AuthService],
        title: 'Namespace'
      }
    ]
  }
];
