import { Routes } from '@angular/router';

import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';

import { AuthService } from '../../authentication/auth.service';

export const BIE_EXPRESS_ROUTES: Routes = [
  {
    path: 'profile_bie/express',
    loadComponent: () => import('./bie-express.component').then(m => m.BieExpressComponent),
    canActivate: [AuthService],
    title: 'Express BIE',
    providers: [{ provide: MatDialogRef, useValue: {} }, { provide: MAT_DIALOG_DATA, useValue: [] }]
  }
];
