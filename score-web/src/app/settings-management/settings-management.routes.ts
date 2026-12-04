import { Routes } from '@angular/router';

import { canActivateUser, ONLY_ADMINISTRATORS } from '../authentication/can-activate-user';
import { SettingsAccountComponent } from './settings-account/settings-account.component';

import { SettingsApplicationSettingsComponent } from './settings-application-settings/settings-application-settings.component';

import { EmailValidationComponent } from './email-validation/email-validation.component';
import { SettingsMailTemplatesComponent } from './settings-mail-templates/settings-mail-templates.component';
import { SettingsPreferencesComponent } from './settings-preferences/settings-preferences.component';

const signedIn = canActivateUser();
/** A user who may not change the application settings goes to the first page of the account settings. */
const administrator = canActivateUser(ONLY_ADMINISTRATORS, '/settings/account/personal-info');

export const SETTINGS_MANAGEMENT_ROUTES: Routes = [
  {
    path: 'settings/account',
    pathMatch: 'full',
    redirectTo: 'settings/account/personal-info'
  },
  {
    path: 'settings/account/personal-info',
    component: SettingsAccountComponent,
    data: { section: 'personal-info' },
    canActivate: [signedIn],
    title: 'Personal Info'
  },
  {
    path: 'settings/account/password',
    component: SettingsAccountComponent,
    data: { section: 'password' },
    canActivate: [signedIn],
    title: 'Change password'
  },
  {
    path: 'settings/account/passkeys',
    component: SettingsAccountComponent,
    data: { section: 'passkeys' },
    canActivate: [signedIn],
    title: 'Passkeys'
  },
  {
    path: 'settings/email_validation',
    component: EmailValidationComponent,
    canActivate: [signedIn],
    title: 'Email Validation',
  },
  {
    path: 'settings/preferences',
    component: SettingsPreferencesComponent,
    canActivate: [signedIn],
    title: 'Preferences'
  },
  {
    path: 'settings/application_settings',
    pathMatch: 'full',
    redirectTo: 'settings/application_settings/features'
  },
  {
    path: 'settings/application_settings/features',
    component: SettingsApplicationSettingsComponent,
    data: { section: 'features' },
    canActivate: [administrator],
    title: 'Application Features'
  },
  {
    path: 'settings/application_settings/smtp',
    component: SettingsApplicationSettingsComponent,
    data: { section: 'smtp' },
    canActivate: [administrator],
    title: 'SMTP Settings'
  },
  {
    path: 'settings/application_settings/filename-expressions',
    component: SettingsApplicationSettingsComponent,
    data: { section: 'filename-expressions' },
    canActivate: [administrator],
    title: 'Filename Expressions'
  },
  {
    path: 'settings/application_settings/web-page',
    component: SettingsApplicationSettingsComponent,
    data: { section: 'web-page' },
    canActivate: [administrator],
    title: 'Web Page Settings'
  },
  {
    path: 'settings/application_settings/mail-templates',
    component: SettingsMailTemplatesComponent,
    canActivate: [administrator],
    title: 'Mail Templates'
  }
];
