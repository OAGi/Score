import { Component, HostListener, OnDestroy, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { AuthService } from '../../authentication/auth.service';
import { SettingsApplicationSettingsService } from './domain/settings-application-settings.service';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ConfirmDialogService } from '../../common/confirm-dialog/confirm-dialog.service';
import { WebPageInfo } from '../../basis/about/domain/about';
import { DomSanitizer, SafeHtml, SafeResourceUrl } from '@angular/platform-browser';
import { WebPageInfoService } from '../../basis/basis.service';
import { EMPTY, forkJoin, Observable, of, Subject } from 'rxjs';
import { catchError, debounceTime, distinctUntilChanged, map, switchMap, takeUntil, tap } from 'rxjs/operators';
import { ApplicationSettingsInfo, SMTP_SECRETS, SmtpSecret } from './domain/application-settings';
import {
  detectOAuth2Preset,
  isMicrosoftPreset,
  microsoftAuthorizationUrl,
  microsoftTenant,
  microsoftTokenUrl,
  oauth2Preset,
  presetValues,
  SMTP_OAUTH2_PRESETS,
  SmtpOAuth2PresetId
} from './domain/smtp-oauth2-presets';
import {
  isTlsProtocolSelected,
  SmtpErrors,
  TLS_PROTOCOLS,
  toggleTlsProtocol,
  validateSmtpSettings
} from './domain/smtp-settings-validation';
import { MailService } from '../../common/score-mail.service';
import { HttpErrorResponse } from '@angular/common/http';
import { BasePageComponent } from '../../common/base-page/base-page.component';
import { SettingsMenuComponent } from '../settings-menu/settings-menu.component';
import { MatCard, MatCardContent } from '@angular/material/card';
import { MatToolbar } from '@angular/material/toolbar';
import { MatLabel, MatFormField } from '@angular/material/form-field';
import { MatButton, MatIconButton } from '@angular/material/button';
import { MatTooltip } from '@angular/material/tooltip';
import { FormsModule } from '@angular/forms';
import { MatCheckbox } from '@angular/material/checkbox';
import { FilenameExpressionInputComponent } from './filename-expression-input.component';
import { NgTemplateOutlet, NgStyle } from '@angular/common';
import { CdkTextareaAutosize } from '@angular/cdk/text-field';
import { MarkdownComponent } from 'ngx-markdown';
import { MARKDOWN_PROVIDERS } from '../../common/markdown-providers';
import { MatInput } from '@angular/material/input';
import { MatIcon } from '@angular/material/icon';

export type ApplicationSettingsSection = 'features' | 'smtp' | 'filename-expressions' | 'web-page';

const APPLICATION_SETTINGS_SECTIONS: Record<ApplicationSettingsSection, string> = {
  'features': 'Application Features',
  'smtp': 'SMTP Settings',
  'filename-expressions': 'Filename Expressions',
  'web-page': 'Web Page Settings'
};

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [BasePageComponent, SettingsMenuComponent, MatCard, MatToolbar, MatCardContent, MatLabel, MatButton, MatTooltip, FormsModule, MatCheckbox, FilenameExpressionInputComponent, NgTemplateOutlet, CdkTextareaAutosize, MarkdownComponent, NgStyle, MatFormField, MatInput, MatIcon, MatIconButton],
  providers: [MARKDOWN_PROVIDERS],
  selector: 'score-settings-application-settings',
  styleUrl: './settings-application-settings.component.css',
  templateUrl: './settings-application-settings.component.html'
})
export class SettingsApplicationSettingsComponent implements OnInit, OnDestroy {
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private auth = inject(AuthService);
  private sanitizer = inject(DomSanitizer);
  private settingsService = inject(SettingsApplicationSettingsService);
  private mailService = inject(MailService);
  private confirmDialogService = inject(ConfirmDialogService);
  private webPageInfoService = inject(WebPageInfoService);
  private snackBar = inject(MatSnackBar);

  applicationSettingsInfo: ApplicationSettingsInfo;
  webPageInfo: WebPageInfo;

  /** Which of the application-settings pages is shown (see the routes). */
  section: ApplicationSettingsSection = this.route.snapshot.data['section'] || 'features';

  get sectionTitle(): string {
    return APPLICATION_SETTINGS_SECTIONS[this.section];
  }

  /** The entry of the settings menu that belongs to the page. */
  get menuItem(): string {
    return 'ApplicationSettings:' + this.section;
  }

  loading = false;
  bieSchemaSampleFilename = '';
  bieSchemaSampleDuplicateFilename = '';
  biePackageSchemaSampleFilename = '';
  biePackageSchemaSampleDuplicateFilename = '';
  bieSchemaFilenameExpressionError = '';
  biePackageSchemaFilenameExpressionError = '';
  bieSchemaSamples: FilenameSampleState | null = null;
  biePackageSchemaSamples: FilenameSampleState | null = null;
  bieSchemaValidationMessage = '';
  biePackageSchemaValidationMessage = '';
  readonly commonSampleKeys = ['BIE ID', 'BIE Property Term', 'BIE Display Name', 'BIE Version',
    'BIE DEN', 'BIE Status', 'BIE Remark'];
  readonly packageSampleKeys = ['BIE Package Name', 'BIE Package Version ID', 'BIE Package Version Name'];
  private readonly destroy$ = new Subject<void>();
  /** How often the samples have been reset: it makes the preview after a reset a new request, even if nothing else differs. */
  private sampleResetCount = 0;
  private readonly bieSchemaPreview$ = new Subject<FilenameExpressionPreviewRequest>();
  private readonly biePackageSchemaPreview$ = new Subject<FilenameExpressionPreviewRequest>();

  ngOnInit() {
    this.initializeFilenamePreviewStreams();
    this.loading = true;
    // The cached user info may predate server-side flags such as webBaseUrlConfigured.
    this.auth.reloadUserToken().subscribe();
    forkJoin([
      this.settingsService.load(),
      this.webPageInfoService.load()
    ]).subscribe(([applicationSettingsInfoResp, webPageInfoResp]) => {
      this.applicationSettingsInfo = applicationSettingsInfoResp;
      this.showDefaultTimeoutsAsEmpty();
      this.webPageInfo = new WebPageInfo(webPageInfoResp);
      this.queueBieSchemaFilenamePreview();
      this.queueBiePackageSchemaFilenamePreview();

      this.loading = false;
      this.handleOAuth2Callback();
    }, error => {
      this.loading = false;
    });
  }

  ngOnDestroy() {
    this.destroy$.next();
    this.destroy$.complete();
  }

  safetHtml(str: string): SafeHtml {
    return this.sanitizer.bypassSecurityTrustHtml(str);
  }

  safeResourceUrl(href: string): SafeResourceUrl {
    return this.sanitizer.bypassSecurityTrustResourceUrl(href);
  }

  get isTenantEnabled(): boolean {
    const userToken = this.auth.getUserToken();
    return userToken.tenant.enabled;
  }

  get isBusinessTermEnabled(): boolean {
    const userToken = this.auth.getUserToken();
    return userToken.businessTerm.enabled;
  }

  get isBIEInverseModeEnabled(): boolean {
    const userToken = this.auth.getUserToken();
    return userToken.bie.inverseMode;
  }

  get isFunctionsRequiringEmailTransmissionEnabled(): boolean {
    const userToken = this.auth.getUserToken();
    return userToken.functionsRequiringEmailTransmission.enabled;
  }

  get isBrowseStandardModeEnabled(): boolean {
    const userToken = this.auth.getUserToken();
    return userToken.browseStandardMode.enabled;
  }

  updateTenantConfiguration(value: boolean) {
    const dialogConfig = this.confirmDialogService.newConfig();
    if (value) {
      dialogConfig.data.header = 'Enable multi-tenant mode?';
      dialogConfig.data.content = ['Are you sure you want to switch Score instance to multi-tenant mode?',
        'In the multi-tenant mode, some functionalities such as creating user extensions, BIE reuse, ',
        'BIE uplifting, and business term function will be unavailable.'];
      dialogConfig.data.action = 'Enable';
    } else {
      dialogConfig.data.header = 'Disable multi-tenant mode?';
      dialogConfig.data.content = ['Are you sure you want to switch Score instance to single tenant mode?',
        'You may lose some data in regard to tenants.'];
      dialogConfig.data.action = 'Disable';
    }

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (result) {
          this.settingsService.updateTenantConfiguration(value).subscribe(_ => {
            this.auth.reloadUserToken().subscribe(userToken => {
              if (userToken.tenant.enabled === value) {
                this.snackBar.open('Updated', '', {
                  duration: 3000,
                });
              }
            });
          });
        }
      });
  }

  updateBusinessTermConfiguration(value: boolean) {
    const dialogConfig = this.confirmDialogService.newConfig();
    if (value) {
      dialogConfig.data.header = 'Enable business term function?';
      dialogConfig.data.content = ['Are you sure you want to enable the business term function?',
        'You may lose legacy business term data in BIEs.'];
      dialogConfig.data.action = 'Enable';
    } else {
      dialogConfig.data.header = 'Disable business term function?';
      dialogConfig.data.content = ['Are you sure you want to disable the business term function?',
        'You may lose some data in regard to business terms.'];
      dialogConfig.data.action = 'Disable';
    }

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (result) {
          this.settingsService.updateBusinessTermConfiguration(value).subscribe(_ => {
            this.auth.reloadUserToken().subscribe(userToken => {
              if (userToken.businessTerm.enabled === value) {
                this.snackBar.open('Updated', '', {
                  duration: 3000,
                });
              }
            });
          });
        }
      });
  }

  updateBIEInverseModeConfiguration(value: boolean) {
    const dialogConfig = this.confirmDialogService.newConfig();
    if (value) {
      dialogConfig.data.header = 'Enable BIE inverse mode?';
      dialogConfig.data.content = ['Are you sure you want to enable the BIE inverse mode?',
        'The BIE expression could be failed if system does not have enough memory to express a large size of BIEs.'];
      dialogConfig.data.action = 'Enable';
    } else {
      dialogConfig.data.header = 'Disable BIE inverse mode?';
      dialogConfig.data.content = ['Are you sure you want to disable the BIE inverse mode?'];
      dialogConfig.data.action = 'Disable';
    }

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (result) {
          this.settingsService.updateBIEInverseModeConfiguration(value).subscribe(_ => {
            this.auth.reloadUserToken().subscribe(userToken => {
              if (userToken.bie.inverseMode === value) {
                this.snackBar.open('Updated', '', {
                  duration: 3000,
                });
              }
            });
          });
        }
      });
  }

  get isWebBaseUrlMissingForEmailWorkflows(): boolean {
    const props = this.auth.getUserToken()?.functionsRequiringEmailTransmission;
    return !!props?.enabled && props.webBaseUrlConfigured === false;
  }

  updateFunctionsRequiringEmailTransmissionConfiguration(value: boolean) {
    const dialogConfig = this.confirmDialogService.newConfig();
    if (value) {
      dialogConfig.data.header = 'Enable email-based workflows?';
      dialogConfig.data.content = ['Are you sure you want to enable email-based workflows?',
        'If SMTP settings are incorrect, these functions may not operate properly.'];
      dialogConfig.data.action = 'Enable';
    } else {
      dialogConfig.data.header = 'Disable email-based workflows?';
      dialogConfig.data.content = ['Are you sure you want to disable email-based workflows?'];
      dialogConfig.data.action = 'Disable';
    }

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (result) {
          this.settingsService.updateFunctionsRequiringEmailTransmissionConfiguration(value).subscribe(_ => {
            this.auth.reloadUserToken().subscribe(userToken => {
              if (userToken.functionsRequiringEmailTransmission.enabled === value) {
                this.snackBar.open('Updated', '', {
                  duration: 3000,
                });
              }
            });
          });
        }
      });
  }

  updateBrowseStandardModeConfiguration(value: boolean) {
    const dialogConfig = this.confirmDialogService.newConfig();
    if (value) {
      dialogConfig.data.header = 'Enable Browse Standard mode?';
      dialogConfig.data.content = ['Are you sure you want to enable Browse Standard mode for end-users?',
        'When enabled, end-users will use Browse Standard view.'];
      dialogConfig.data.action = 'Enable';
    } else {
      dialogConfig.data.header = 'Disable Browse Standard mode?';
      dialogConfig.data.content = ['Are you sure you want to disable Browse Standard mode?',
        'When disabled, end-users will use the regular Core Component menu.'];
      dialogConfig.data.action = 'Disable';
    }

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (result) {
          this.settingsService.updateBrowseStandardModeConfiguration(value).subscribe(_ => {
            this.auth.reloadUserToken().subscribe(userToken => {
              if (userToken.browseStandardMode.enabled === value) {
                this.snackBar.open('Updated', '', {
                  duration: 3000,
                });
              }
            });
          });
        }
      });
  }

  @HostListener('document:keydown', ['$event'])
  handleKeyboardEvent($event: KeyboardEvent) {
    const charCode = $event.key?.toLowerCase();

    // Handle 'Ctrl/Command+S'
    const metaOrCtrlKeyPressed = $event.metaKey || $event.ctrlKey;
    if (metaOrCtrlKeyPressed && charCode === 's') {
      if (this.section === 'smtp') {
        if (!this.applicationSettingsInfo?.smtpSettingsInfo) {
          return;
        }
        $event.preventDefault();
        $event.stopPropagation();
        this.updateApplicationSettingsInfo();
      } else if (this.section === 'filename-expressions') {
        if (!this.applicationSettingsInfo) {
          return;
        }
        $event.preventDefault();
        $event.stopPropagation();
        this.updateBieFilenameExpressions();
      } else if (this.section === 'web-page') {
        if (!this.webPageInfo) {
          return;
        }
        $event.preventDefault();
        $event.stopPropagation();
        this.updateWebPageInfo();
      }
    }
  }

  updateWebPageInfo() {
    this.webPageInfoService.update(this.webPageInfo).subscribe(_ => {
      this.webPageInfoService.set(this.webPageInfo);

      this.snackBar.open('Updated', '', {
        duration: 3000,
      });
    });
  }

  /** A stored SMTP secret is never sent to the browser; this tells that an empty box is not an empty secret. */
  clearedSecrets = new Set<SmtpSecret>();

  secretPlaceholder(secret: SmtpSecret): string {
    if (this.clearedSecrets.has(secret)) {
      return '';
    }
    // A stored secret is never sent to the browser, so the dots only tell that there is one.
    return this.applicationSettingsInfo?.smtpSettingsInfo?.[`${secret}Set`] ? '••••••••' : '';
  }

  isSecretStored(secret: SmtpSecret): boolean {
    return !!this.applicationSettingsInfo?.smtpSettingsInfo?.[`${secret}Set`] && !this.clearedSecrets.has(secret);
  }

  clearSecret(secret: SmtpSecret) {
    this.applicationSettingsInfo.smtpSettingsInfo[secret] = '';
    this.clearedSecrets.add(secret);
  }

  readonly tlsProtocols = TLS_PROTOCOLS;
  readonly oauth2Presets = SMTP_OAUTH2_PRESETS;

  /** What the administrator picked; until then, the preset that the saved token URL and scope are. */
  private oauth2PresetChoice: SmtpOAuth2PresetId | null = null;
  private oauth2TenantText: string | null = null;

  get oauth2PresetId(): SmtpOAuth2PresetId {
    const smtp = this.applicationSettingsInfo?.smtpSettingsInfo;
    return this.oauth2PresetChoice ?? detectOAuth2Preset(smtp?.oauth2TokenUrl, smtp?.oauth2Scope);
  }

  get oauth2PresetHint(): string {
    return oauth2Preset(this.oauth2PresetId).hint;
  }

  get oauth2UsesTenant(): boolean {
    return isMicrosoftPreset(this.oauth2PresetId);
  }

  get oauth2Tenant(): string {
    return this.oauth2TenantText ?? microsoftTenant(this.applicationSettingsInfo?.smtpSettingsInfo?.oauth2TokenUrl);
  }

  set oauth2Tenant(tenant: string) {
    this.oauth2TenantText = tenant;
    this.applicationSettingsInfo.smtpSettingsInfo.oauth2TokenUrl = microsoftTokenUrl(tenant);
    this.applicationSettingsInfo.smtpSettingsInfo.oauth2AuthorizationUrl = microsoftAuthorizationUrl(tenant);
  }

  selectOAuth2Preset(id: SmtpOAuth2PresetId) {
    this.oauth2PresetChoice = id;
    const smtp = this.applicationSettingsInfo.smtpSettingsInfo;
    const values = presetValues(id, this.oauth2Tenant);
    if (values.authorizationUrl !== undefined) {
      smtp.oauth2AuthorizationUrl = values.authorizationUrl;
    }
    if (values.tokenUrl !== undefined) {
      smtp.oauth2TokenUrl = values.tokenUrl;
    }
    if (values.scope !== undefined) {
      smtp.oauth2Scope = values.scope;
    }
  }

  get smtpErrors(): SmtpErrors {
    return validateSmtpSettings(this.applicationSettingsInfo?.smtpSettingsInfo);
  }

  /** With OAuth2 the auth username is the mailbox the mail is sent through, which the page names so. */
  get authMethodIsOAuth2(): boolean {
    return this.applicationSettingsInfo?.smtpSettingsInfo?.authMethod === 'OAuth2';
  }

  get hasSmtpErrors(): boolean {
    return Object.keys(this.smtpErrors).length > 0;
  }

  isTlsProtocolSelected(protocol: string): boolean {
    return isTlsProtocolSelected(this.applicationSettingsInfo?.smtpSettingsInfo?.sslProtocols, protocol);
  }

  setTlsProtocol(protocol: string, selected: boolean) {
    const smtp = this.applicationSettingsInfo.smtpSettingsInfo;
    smtp.sslProtocols = toggleTlsProtocol(smtp.sslProtocols, protocol, selected);
  }

  /** A timeout of 0 means the default one, which the box shows with its placeholder instead of a 0. */
  private showDefaultTimeoutsAsEmpty() {
    const smtp = this.applicationSettingsInfo?.smtpSettingsInfo;
    if (smtp) {
      smtp.connectionTimeout = smtp.connectionTimeout || null;
      smtp.readTimeout = smtp.readTimeout || null;
      smtp.writeTimeout = smtp.writeTimeout || null;
    }
  }

  /** Saves the SMTP settings; a secret that was not typed is left as it is stored. */
  private saveSmtpSettings(): Observable<any> {
    const smtpSettingsInfo = { ...this.applicationSettingsInfo.smtpSettingsInfo };
    // Omitted keeps a stored secret; only a typed one replaces it and an empty one (Clear) removes it.
    for (const secret of SMTP_SECRETS) {
      if (!smtpSettingsInfo[secret]) {
        if (this.clearedSecrets.has(secret)) {
          smtpSettingsInfo[secret] = '';
        } else {
          delete smtpSettingsInfo[secret];
        }
      }
      delete smtpSettingsInfo[`${secret}Set`];
    }
    smtpSettingsInfo.connectionTimeout = Number(smtpSettingsInfo.connectionTimeout) || 0;
    smtpSettingsInfo.readTimeout = Number(smtpSettingsInfo.readTimeout) || 0;
    smtpSettingsInfo.writeTimeout = Number(smtpSettingsInfo.writeTimeout) || 0;

    return this.settingsService.update({ smtpSettingsInfo } as ApplicationSettingsInfo).pipe(tap(_ => {
      const stored = this.applicationSettingsInfo.smtpSettingsInfo;
      for (const secret of SMTP_SECRETS) {
        if (smtpSettingsInfo[secret] !== undefined) {
          stored[`${secret}Set`] = smtpSettingsInfo[secret] !== '';
        }
        stored[secret] = undefined;
      }
      this.clearedSecrets.clear();
    }));
  }

  updateApplicationSettingsInfo() {
    if (this.hasSmtpErrors) {
      return;
    }
    this.saveSmtpSettings().subscribe(_ => {
      this.snackBar.open('Updated', '', {
        duration: 3000,
      });
    });
  }

  /** Where the provider sends the administrator back to after the sign-in: this page. */
  get oauth2RedirectUri(): string {
    return window.location.origin + window.location.pathname;
  }

  /** The sign-in needs the addresses and the client ID, which the server reads from what is saved. */
  get canAuthorizeSmtpOAuth2(): boolean {
    const smtp = this.applicationSettingsInfo?.smtpSettingsInfo;
    return !!smtp && !this.hasSmtpErrors && !this.loading
      && !!smtp.oauth2AuthorizationUrl?.trim() && !!smtp.oauth2TokenUrl?.trim() && !!smtp.oauth2ClientId?.trim();
  }

  /** Saves the settings, then sends the administrator to the sign-in page of the mail provider. */
  authorizeSmtpOAuth2() {
    if (!this.canAuthorizeSmtpOAuth2) {
      return;
    }
    this.loading = true;
    this.saveSmtpSettings().pipe(
      switchMap(() => this.settingsService.authorizeSmtpOAuth2(this.oauth2RedirectUri))
    ).subscribe({
      next: response => window.location.assign(response.authorizationUrl),
      error: () => {
        this.loading = false;
      }
    });
  }

  /** The provider sends the administrator back to this page with a code (or an error) in the address. */
  private handleOAuth2Callback() {
    const params = this.route.snapshot.queryParamMap;
    const code = params.get('code');
    const state = params.get('state');
    const error = params.get('error');
    if (!code && !error) {
      return;
    }
    this.router.navigate([], { queryParams: {}, replaceUrl: true });
    if (error || !code || !state) {
      this.snackBar.open('The sign-in at the mail provider was not completed' + (error ? ' (' + error + ').' : '.'), 'Close', {
        duration: 8000,
      });
      return;
    }
    this.loading = true;
    this.settingsService.completeSmtpOAuth2(code, state).pipe(
      switchMap(() => this.settingsService.load())
    ).subscribe({
      next: info => {
        this.applicationSettingsInfo = info;
        this.showDefaultTimeoutsAsEmpty();
        this.loading = false;
        this.snackBar.open('The refresh token has been stored.', '', {
          duration: 5000,
        });
      },
      error: () => {
        this.loading = false;
      }
    });
  }

  updateBieFilenameExpressions() {
    const bieSchemaFilenameExpression = this.applicationSettingsInfo?.bieSchemaFilenameExpression || '';
    const biePackageSchemaFilenameExpression = this.applicationSettingsInfo?.biePackageSchemaFilenameExpression || '';
    const bieSchemaFilenameDuplicateHandlerExpression =
      this.applicationSettingsInfo?.bieSchemaFilenameDuplicateHandlerExpression || '';
    const biePackageSchemaFilenameDuplicateHandlerExpression =
      this.applicationSettingsInfo?.biePackageSchemaFilenameDuplicateHandlerExpression || '';
    forkJoin([
      this.settingsService.validateFilenameExpression(
        'bie-schema',
        bieSchemaFilenameExpression,
        bieSchemaFilenameDuplicateHandlerExpression
      ).pipe(
        map(() => {
          this.setFilenameExpressionError('bie-schema', '');
          return true;
        }),
        catchError(error => {
          this.setFilenamePreview('bie-schema', '', '');
          this.setFilenameExpressionError('bie-schema', this.getFilenameExpressionErrorMessage(error));
          return of(false);
        })
      ),
      this.settingsService.validateFilenameExpression(
        'bie-package-schema',
        biePackageSchemaFilenameExpression,
        biePackageSchemaFilenameDuplicateHandlerExpression
      ).pipe(
        map(() => {
          this.setFilenameExpressionError('bie-package-schema', '');
          return true;
        }),
        catchError(error => {
          this.setFilenamePreview('bie-package-schema', '', '');
          this.setFilenameExpressionError('bie-package-schema', this.getFilenameExpressionErrorMessage(error));
          return of(false);
        })
      )
    ]).subscribe(([isBieSchemaValid, isBiePackageSchemaValid]) => {
      if (!isBieSchemaValid || !isBiePackageSchemaValid) {
        return;
      }

      this.settingsService.updateBieFilenameExpressions(
        bieSchemaFilenameExpression,
        biePackageSchemaFilenameExpression,
        bieSchemaFilenameDuplicateHandlerExpression,
        biePackageSchemaFilenameDuplicateHandlerExpression
      ).subscribe(__ => {
        this.snackBar.open('Updated', '', {
          duration: 3000,
        });
      });
    });
  }

  testEmailSettings() {
    this.loading = true;

    this.mailService.sendTestMail().subscribe(_ => {
      this.snackBar.open('The test message has been sent.', '', {
        duration: 3000,
      });
      this.loading = false;
    }, error => {
      this.loading = false;
    });
  }

  queueBieSchemaFilenamePreview() {
    this.setFilenameExpressionError('bie-schema', '');
    this.bieSchemaValidationMessage = '';
    this.bieSchemaPreview$.next(this.getBieSchemaFilenamePreviewRequest());
  }

  queueBiePackageSchemaFilenamePreview() {
    this.setFilenameExpressionError('bie-package-schema', '');
    this.biePackageSchemaValidationMessage = '';
    this.biePackageSchemaPreview$.next(this.getBiePackageSchemaFilenamePreviewRequest());
  }

  samplesOf(type: FilenameExpressionType): FilenameSampleState | null {
    return type === 'bie-schema' ? this.bieSchemaSamples : this.biePackageSchemaSamples;
  }

  sampleKeysOf(type: FilenameExpressionType): string[] {
    return type === 'bie-schema' ? this.commonSampleKeys : [...this.commonSampleKeys, ...this.packageSampleKeys];
  }

  queuePreview(type: FilenameExpressionType) {
    if (type === 'bie-schema') {
      this.queueBieSchemaFilenamePreview();
    } else {
      this.queueBiePackageSchemaFilenamePreview();
    }
  }

  setSampleValue(type: FilenameExpressionType, key: string, value: string) {
    this.samplesOf(type)!.values[key] = value;
    this.queuePreview(type);
  }

  setSampleBusinessContextName(type: FilenameExpressionType, index: number, value: string) {
    this.samplesOf(type)!.businessContextNames[index] = value;
    this.queuePreview(type);
  }

  addSampleBusinessContextName(type: FilenameExpressionType) {
    const samples = this.samplesOf(type)!;
    samples.businessContextNames.push('Business Context ' + (samples.businessContextNames.length + 1));
    this.queuePreview(type);
  }

  removeSampleBusinessContextName(type: FilenameExpressionType, index: number) {
    this.samplesOf(type)!.businessContextNames.splice(index, 1);
    this.queuePreview(type);
  }

  resetSamples(type: FilenameExpressionType) {
    if (type === 'bie-schema') {
      this.bieSchemaSamples = null;
    } else {
      this.biePackageSchemaSamples = null;
    }
    // The samples come back with the preview only.
    this.sampleResetCount++;
    this.queuePreview(type);
  }

  trackByIndex(index: number): number {
    return index;
  }

  validateExpression(type: FilenameExpressionType) {
    const request = type === 'bie-schema'
      ? this.getBieSchemaFilenamePreviewRequest() : this.getBiePackageSchemaFilenamePreviewRequest();
    this.settingsService.validateFilenameExpression(type, request.expression, request.duplicateHandlerExpression)
      .subscribe({
        next: () => {
          this.setFilenameExpressionError(type, '');
          this.setValidationMessage(type, 'The expression is valid.');
        },
        error: error => {
          this.setValidationMessage(type, '');
          this.setFilenameExpressionError(type, this.getFilenameExpressionErrorMessage(error));
        }
      });
  }

  private setValidationMessage(type: FilenameExpressionType, message: string) {
    if (type === 'bie-schema') {
      this.bieSchemaValidationMessage = message;
    } else {
      this.biePackageSchemaValidationMessage = message;
    }
  }

  private initializeFilenamePreviewStreams() {
    this.bieSchemaPreview$.pipe(
      debounceTime(300),
      distinctUntilChanged(isSameFilenameExpressionPreviewRequest),
      switchMap(request => this.settingsService.previewFilenameExpression(
        'bie-schema',
        request.expression,
        request.duplicateHandlerExpression,
        request.sampleValues,
        request.sampleBusinessContextNames
      ).pipe(
        catchError(error => {
          this.setFilenamePreview('bie-schema', '', '');
          this.setFilenameExpressionError('bie-schema', this.getFilenameExpressionErrorMessage(error));
          return EMPTY;
        })
      )),
      takeUntil(this.destroy$)
    ).subscribe(preview => {
      this.setFilenamePreview('bie-schema', preview.sampleFilename, preview.sampleDuplicateFilename);
      if (!this.bieSchemaSamples) {
        this.bieSchemaSamples = {
          values: { ...preview.sampleValues },
          businessContextNames: [...preview.sampleBusinessContextNames]
        };
      }
      this.setFilenameExpressionError('bie-schema', '');
    });

    this.biePackageSchemaPreview$.pipe(
      debounceTime(300),
      distinctUntilChanged(isSameFilenameExpressionPreviewRequest),
      switchMap(request => this.settingsService.previewFilenameExpression(
        'bie-package-schema',
        request.expression,
        request.duplicateHandlerExpression,
        request.sampleValues,
        request.sampleBusinessContextNames
      ).pipe(
        catchError(error => {
          this.setFilenamePreview('bie-package-schema', '', '');
          this.setFilenameExpressionError('bie-package-schema', this.getFilenameExpressionErrorMessage(error));
          return EMPTY;
        })
      )),
      takeUntil(this.destroy$)
    ).subscribe(preview => {
      this.setFilenamePreview('bie-package-schema', preview.sampleFilename, preview.sampleDuplicateFilename);
      if (!this.biePackageSchemaSamples) {
        this.biePackageSchemaSamples = {
          values: { ...preview.sampleValues },
          businessContextNames: [...preview.sampleBusinessContextNames]
        };
      }
      this.setFilenameExpressionError('bie-package-schema', '');
    });
  }

  private getBieSchemaFilenamePreviewRequest(): FilenameExpressionPreviewRequest {
    return {
      expression: this.applicationSettingsInfo?.bieSchemaFilenameExpression || '',
      duplicateHandlerExpression: this.applicationSettingsInfo?.bieSchemaFilenameDuplicateHandlerExpression || '',
      sampleValues: this.bieSchemaSamples ? { ...this.bieSchemaSamples.values } : undefined,
      sampleBusinessContextNames: this.bieSchemaSamples ? [...this.bieSchemaSamples.businessContextNames] : undefined,
      sampleResetCount: this.sampleResetCount
    };
  }

  private getBiePackageSchemaFilenamePreviewRequest(): FilenameExpressionPreviewRequest {
    return {
      expression: this.applicationSettingsInfo?.biePackageSchemaFilenameExpression || '',
      duplicateHandlerExpression: this.applicationSettingsInfo?.biePackageSchemaFilenameDuplicateHandlerExpression || '',
      sampleValues: this.biePackageSchemaSamples ? { ...this.biePackageSchemaSamples.values } : undefined,
      sampleBusinessContextNames: this.biePackageSchemaSamples ? [...this.biePackageSchemaSamples.businessContextNames] : undefined,
      sampleResetCount: this.sampleResetCount
    };
  }

  private setFilenamePreview(type: 'bie-schema' | 'bie-package-schema',
                             sampleFilename: string,
                             sampleDuplicateFilename: string) {
    if (type === 'bie-schema') {
      this.bieSchemaSampleFilename = sampleFilename;
      this.bieSchemaSampleDuplicateFilename = sampleDuplicateFilename;
      return;
    }

    this.biePackageSchemaSampleFilename = sampleFilename;
    this.biePackageSchemaSampleDuplicateFilename = sampleDuplicateFilename;
  }

  private setFilenameExpressionError(type: 'bie-schema' | 'bie-package-schema', message: string) {
    if (type === 'bie-schema') {
      this.bieSchemaFilenameExpressionError = message;
      return;
    }

    this.biePackageSchemaFilenameExpressionError = message;
  }

  private getFilenameExpressionErrorMessage(error: HttpErrorResponse): string {
    return error?.headers?.get('x-error-message')
      || error?.error?.message
      || error?.message
      || 'Invalid filename expression.';
  }

}

type FilenameExpressionType = 'bie-schema' | 'bie-package-schema';

interface FilenameSampleState {
  values: Record<string, string>;
  businessContextNames: string[];
}

interface FilenameExpressionPreviewRequest {
  expression: string;
  duplicateHandlerExpression: string;
  sampleValues?: Record<string, string>;
  sampleBusinessContextNames?: string[];
  sampleResetCount: number;
}

function isSameFilenameExpressionPreviewRequest(
  previous: FilenameExpressionPreviewRequest,
  current: FilenameExpressionPreviewRequest
): boolean {
  return previous.sampleResetCount === current.sampleResetCount
    && previous.expression === current.expression
    && previous.duplicateHandlerExpression === current.duplicateHandlerExpression
    && JSON.stringify(previous.sampleValues) === JSON.stringify(current.sampleValues)
    && JSON.stringify(previous.sampleBusinessContextNames) === JSON.stringify(current.sampleBusinessContextNames);
}
