import { ApplicationConfig, provideZoneChangeDetection } from '@angular/core';
import { ActivatedRouteSnapshot, BaseRouteReuseStrategy, provideRouter, RouteReuseStrategy, TitleStrategy, withRouterConfig } from '@angular/router';
import { provideAnimationsAsync } from '@angular/platform-browser/animations/async';
import { MatIconRegistry } from '@angular/material/icon';
import { HTTP_INTERCEPTORS, HttpClient, provideHttpClient, withInterceptorsFromDi } from '@angular/common/http';
import { provideTranslateService } from '@ngx-translate/core';
import { provideTranslateHttpLoader } from '@ngx-translate/http-loader';
import { RxStompService, rxStompServiceFactory } from './common/score-rx-stomp';
import { AuthService, ErrorAlertInterceptor, XhrInterceptor } from './authentication/auth.service';
import { SCORE_WEBAPP_ROUTES } from './basis/routes';
import { WebPageInfoService } from './basis/basis.service';
import { MailService } from './common/score-mail.service';
import { AppTitleStrategy } from './common/app-title.strategy';

class ShouldReuseRouteFalseRouteReuseStrategy extends BaseRouteReuseStrategy {
  shouldReuseRoute(future: ActivatedRouteSnapshot, curr: ActivatedRouteSnapshot): boolean {
    return false;
  }
}

export const appConfig: ApplicationConfig = {
  providers: [
    provideZoneChangeDetection(),
    provideAnimationsAsync(),
    provideRouter(SCORE_WEBAPP_ROUTES, withRouterConfig({ onSameUrlNavigation: 'reload' })),
    provideHttpClient(withInterceptorsFromDi()),
    provideTranslateService({
      loader: provideTranslateHttpLoader({ prefix: './assets/i18n/', suffix: '.json' })
    }),
    MatIconRegistry,
    { provide: RouteReuseStrategy, useClass: ShouldReuseRouteFalseRouteReuseStrategy },
    { provide: TitleStrategy, useClass: AppTitleStrategy },
    AuthService,
    WebPageInfoService,
    MailService,
    { provide: HTTP_INTERCEPTORS, useClass: XhrInterceptor, multi: true },
    { provide: HTTP_INTERCEPTORS, useClass: ErrorAlertInterceptor, multi: true },
    {
      provide: RxStompService,
      useFactory: rxStompServiceFactory,
      deps: [HttpClient]
    }
  ]
};
