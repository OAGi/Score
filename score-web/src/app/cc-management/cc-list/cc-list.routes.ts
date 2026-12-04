import { Routes } from '@angular/router';

import { AuthService } from '../../authentication/auth.service';

export const CC_LIST_ROUTES: Routes = [
  {
    path: 'core_component',
    loadComponent: () => import('./cc-list.component').then(m => m.CcListComponent),
    canActivate: [AuthService],
    title: 'Core Component'
  }
];
