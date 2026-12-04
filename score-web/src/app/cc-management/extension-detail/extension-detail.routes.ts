import { Routes } from '@angular/router';

import { AuthService } from '../../authentication/auth.service';

export const EXTENSION_DETAIL_ROUTES: Routes = [
  {
    path: 'core_component/extension/:manifestId',
    children: [
      {
        path: '**',
        loadComponent: () => import('./extension-detail.component').then(m => m.ExtensionDetailComponent),
        canActivate: [AuthService],
        title: 'Core Component'
      }
    ]
  }
];
