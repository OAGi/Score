import {Routes} from '@angular/router';

import {AuthService} from '../../authentication/auth.service';

export const ACC_DETAIL_ROUTES: Routes = [
  {
    path: 'core_component/acc/:manifestId',
    children: [
      {
        path: '**',
        loadComponent: () => import('./acc-detail.component').then(m => m.AccDetailComponent),
        canActivate: [AuthService],
        title: 'Core Component'
      }
    ]
  }
];
