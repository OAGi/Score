import { Component, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import { AuthService } from '../../authentication/auth.service';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ConfirmDialogService } from '../../common/confirm-dialog/confirm-dialog.service';
import { DomSanitizer } from '@angular/platform-browser';
import { PreferencesInfo } from './domain/preferences';
import { SettingsPreferencesService } from './domain/settings-preferences.service';
import { BasePageComponent } from '../../common/base-page/base-page.component';
import { SettingsMenuComponent } from '../settings-menu/settings-menu.component';
import { MatCard, MatCardContent } from '@angular/material/card';
import { MatToolbar } from '@angular/material/toolbar';
import { MatLabel, MatFormField, MatError } from '@angular/material/form-field';
import { MatButton } from '@angular/material/button';
import { MatInput } from '@angular/material/input';
import { FormsModule } from '@angular/forms';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [BasePageComponent, SettingsMenuComponent, MatCard, MatToolbar, MatCardContent, MatLabel, MatButton, MatFormField, MatInput, FormsModule, MatError],
  selector: 'score-settings-preferences',
  styleUrl: './settings-preferences.component.css',
  templateUrl: './settings-preferences.component.html'
})
export class SettingsPreferencesComponent implements OnInit {
  private auth = inject(AuthService);
  private sanitizer = inject(DomSanitizer);
  private confirmDialogService = inject(ConfirmDialogService);
  private preferencesService = inject(SettingsPreferencesService);
  private snackBar = inject(MatSnackBar);

  preferencesInfo: PreferencesInfo;

  title = 'Preferences';
  loading = false;

  ngOnInit() {
    this.loading = true;

    this.preferencesService.load(this.auth.getUserToken()).subscribe(preferencesInfo => {
      this.preferencesInfo = preferencesInfo;
      this.loading = false;
    }, error => {
      this.loading = false;
    });
  }

  toggleSelection(column: {
    name: string,
    selected: boolean
  }) {
    column.selected = !column.selected;
  }

  updateBrowserView(value: boolean) {
    this.preferencesInfo.viewSettingsInfo.pageSettings.browserViewMode = value;
    this.preferencesService.updateBrowserViewMode(this.auth.getUserToken(), value).subscribe(_ => {
      this.snackBar.open('Updated', '', {
        duration: 3000,
      });
    });
  }

  get isBrowserViewEnabled(): boolean {
    return this.preferencesInfo.viewSettingsInfo.pageSettings.browserViewMode;
  }

  updatePreferences() {
    this.preferencesService.updateViewSettingsInfo(this.auth.getUserToken(), this.preferencesInfo).subscribe(_ => {
      this.snackBar.open('Updated', '', {
        duration: 3000,
      });
    });
  }

}
