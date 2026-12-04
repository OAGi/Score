import { AgencyIdListListComponent } from './agency-id-list-list/agency-id-list-list.component';
import { Routes } from '@angular/router';
import { AuthService } from '../authentication/auth.service';

import { AgencyIdListDetailComponent } from './agency-id-list-detail/agency-id-list-detail.component';

export const AGENCY_ID_LIST_ROUTES: Routes = [
  {
    path: 'agency_id_list',
    children: [
      {
        path: '',
        component: AgencyIdListListComponent,
        canActivate: [AuthService],
        title: 'Agency ID List'
      },
      {
        path: ':manifestId',
        component: AgencyIdListDetailComponent,
        canActivate: [AuthService],
        title: 'Agency ID List'
      }
    ]
  }
];
