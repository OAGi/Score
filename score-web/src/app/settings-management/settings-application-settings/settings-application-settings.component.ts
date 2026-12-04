import { Component, HostListener, OnDestroy, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import {ActivatedRoute} from '@angular/router';
import {AuthService} from '../../authentication/auth.service';
import {SettingsApplicationSettingsService} from './domain/settings-application-settings.service';
import {MatSnackBar} from '@angular/material/snack-bar';
import {ConfirmDialogService} from '../../common/confirm-dialog/confirm-dialog.service';
import {WebPageInfo} from '../../basis/about/domain/about';
import {DomSanitizer, SafeHtml, SafeResourceUrl} from '@angular/platform-browser';
import {WebPageInfoService} from '../../basis/basis.service';
import {EMPTY, forkJoin, of, Subject} from 'rxjs';
import {catchError, debounceTime, distinctUntilChanged, map, switchMap, takeUntil} from 'rxjs/operators';
import {ApplicationSettingsInfo} from './domain/application-settings';
import {MailService} from '../../common/score-mail.service';
import {HttpErrorResponse} from '@angular/common/http';
import { BasePageComponent } from '../../common/base-page/base-page.component';
import { SettingsMenuComponent } from '../settings-menu/settings-menu.component';
import {MatCard, MatCardContent} from '@angular/material/card';
import {MatToolbar} from '@angular/material/toolbar';
import {MatLabel, MatFormField} from '@angular/material/form-field';
import {MatButton, MatIconButton} from '@angular/material/button';
import {MatTooltip} from '@angular/material/tooltip';
import { FormsModule } from '@angular/forms';
import {MatCheckbox} from '@angular/material/checkbox';
import { FilenameExpressionInputComponent } from './filename-expression-input.component';
import { NgTemplateOutlet, NgStyle } from '@angular/common';
import {CdkTextareaAutosize} from '@angular/cdk/text-field';
import { MarkdownComponent } from 'ngx-markdown';
import {MARKDOWN_PROVIDERS} from '../../common/markdown-providers';
import {MatInput} from '@angular/material/input';
import {MatIcon} from '@angular/material/icon';

export type ApplicationSettingsSection = 'features' | 'smtp' | 'filename-expressions' | 'web-page';

const APPLICATION_SETTINGS_SECTIONS: Record<ApplicationSettingsSection, string> = {
  'features': 'Application Features',
  'smtp': 'SMTP Settings',
  'filename-expressions': 'Filename Expressions',
  'web-page': 'Web Page Settings'
};

@Component({
    selector: 'score-settings-application-settings',
    templateUrl: './settings-application-settings.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    styleUrls: ['./settings-application-settings.component.css'],
    imports: [BasePageComponent, SettingsMenuComponent, MatCard, MatToolbar, MatCardContent, MatLabel, MatButton, MatTooltip, FormsModule, MatCheckbox, FilenameExpressionInputComponent, NgTemplateOutlet, CdkTextareaAutosize, MarkdownComponent, NgStyle, MatFormField, MatInput, MatIcon, MatIconButton],
    providers: [MARKDOWN_PROVIDERS]
})
export class SettingsApplicationSettingsComponent implements OnInit, OnDestroy {
  private route = inject(ActivatedRoute);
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
      this.webPageInfo = new WebPageInfo(webPageInfoResp);
      this.queueBieSchemaFilenamePreview();
      this.queueBiePackageSchemaFilenamePreview();

      this.loading = false;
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

  /** The stored SMTP password is never sent to the browser; this tells that an empty box is not an empty password. */
  authPasswordCleared = false;

  get authPasswordPlaceholder(): string {
    if (this.authPasswordCleared) {
      return 'The password will be cleared';
    }
    return this.applicationSettingsInfo?.smtpSettingsInfo?.authPasswordSet ? 'Unchanged' : '';
  }

  clearAuthPassword() {
    this.applicationSettingsInfo.smtpSettingsInfo.authPassword = '';
    this.authPasswordCleared = true;
  }

  updateApplicationSettingsInfo() {
    const smtpSettingsInfo = {...this.applicationSettingsInfo.smtpSettingsInfo};
    // Omitted keeps the stored password; only a typed one replaces it and an empty one (Clear) removes it.
    if (!smtpSettingsInfo.authPassword) {
      if (this.authPasswordCleared) {
        smtpSettingsInfo.authPassword = '';
      } else {
        delete smtpSettingsInfo.authPassword;
      }
    }
    delete smtpSettingsInfo.authPasswordSet;

    this.settingsService.update({smtpSettingsInfo} as ApplicationSettingsInfo).subscribe(_ => {
      const stored = this.applicationSettingsInfo.smtpSettingsInfo;
      if (smtpSettingsInfo.authPassword !== undefined) {
        stored.authPasswordSet = smtpSettingsInfo.authPassword !== '';
      }
      stored.authPassword = undefined;
      this.authPasswordCleared = false;
      this.snackBar.open('Updated', '', {
        duration: 3000,
      });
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
          values: {...preview.sampleValues},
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
          values: {...preview.sampleValues},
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
      sampleValues: this.bieSchemaSamples ? {...this.bieSchemaSamples.values} : undefined,
      sampleBusinessContextNames: this.bieSchemaSamples ? [...this.bieSchemaSamples.businessContextNames] : undefined,
      sampleResetCount: this.sampleResetCount
    };
  }

  private getBiePackageSchemaFilenamePreviewRequest(): FilenameExpressionPreviewRequest {
    return {
      expression: this.applicationSettingsInfo?.biePackageSchemaFilenameExpression || '',
      duplicateHandlerExpression: this.applicationSettingsInfo?.biePackageSchemaFilenameDuplicateHandlerExpression || '',
      sampleValues: this.biePackageSchemaSamples ? {...this.biePackageSchemaSamples.values} : undefined,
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
