import {Routes} from '@angular/router';

import {AuthService} from '../../authentication/auth.service';

export const BDT_DETAIL_ROUTES: Routes = [
  {
    path: 'data_type/:manifestId',
    children: [
      {
        path: '**',
        loadComponent: () => import('./bdt-detail.component').then(m => m.BdtDetailComponent),
        canActivate: [AuthService],
        title: 'Data Type'
      }
    ]
  }
];
