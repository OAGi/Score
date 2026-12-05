import { Component, OnInit, Input, inject, ChangeDetectionStrategy } from '@angular/core';
import { AuthService } from '../../authentication/auth.service';
import { MatList, MatListItem } from '@angular/material/list';
import { RouterLink } from '@angular/router';
import { MatIcon } from '@angular/material/icon';
import { MatLine } from '@angular/material/grid-list';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [MatList, MatListItem, RouterLink, MatIcon, MatLine],
  selector: 'score-settings-menu',
  styleUrl: './settings-menu.component.css',
  templateUrl: './settings-menu.component.html'
})
export class SettingsMenuComponent implements OnInit {
  /** The highlighted entry: Account's pages (PersonalInfo, Password, Passkeys), Preferences or an ApplicationSettings:<section> page. */
  @Input() active: string | null = null;
  private auth = inject(AuthService);

  ngOnInit(): void {
  }

  /** Account is highlighted on all of its pages. */
  get accountActive(): boolean {
    return ['PersonalInfo', 'Password', 'Passkeys'].includes(this.active);
  }

  readonly applicationSettingsItems: { key: string, label: string, indent?: boolean }[] = [
    { key: 'features', label: 'Application Features' },
    { key: 'smtp', label: 'SMTP Settings' },
    { key: 'mail-templates', label: 'Mail Templates', indent: true },
    { key: 'filename-expressions', label: 'Filename Expressions' },
    { key: 'web-page', label: 'Web Page Settings' }
  ];

  /** Application settings is highlighted on all of its pages. */
  get applicationSettingsActive(): boolean {
    return !!this.active && this.active.startsWith('ApplicationSettings');
  }

  /** A local account has a password to change; one that signs in through single sign-on does not. */
  get hasPassword(): boolean {
    const authentication = this.auth.getUserToken().authentication;
    return authentication === 'basic' || authentication === 'passkey';
  }

  get hasPasskeys(): boolean {
    return this.auth.canUsePasskeys();
  }

  get isAdmin(): boolean {
    return this.auth.isAdmin();
  }

}
