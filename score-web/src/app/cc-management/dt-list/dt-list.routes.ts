import { Routes } from '@angular/router';

import { AuthService } from '../../authentication/auth.service';

export const DT_LIST_ROUTES: Routes = [
  {
    path: 'data_type',
    loadComponent: () => import('./dt-list.component').then(m => m.DtListComponent),
    canActivate: [AuthService],
    title: 'Data Type'
  }
];
