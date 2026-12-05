import { TestBed } from '@angular/core/testing';
import { Router, RouteReuseStrategy, TitleStrategy } from '@angular/router';
import { HTTP_INTERCEPTORS } from '@angular/common/http';
import { TranslateService } from '@ngx-translate/core';
import { RxStompService } from './common/score-rx-stomp';
import { AppTitleStrategy } from './common/app-title.strategy';
import { ErrorAlertInterceptor, XhrInterceptor } from './authentication/auth.service';
import { SCORE_WEBAPP_ROUTES } from './basis/routes';
import { appConfig } from './app.config';

/** What the application gets when it starts: the router and its strategies, the HTTP interceptors, translation, markdown. */
describe('appConfig', () => {
  beforeEach(() => TestBed.configureTestingModule({ providers: appConfig.providers }));

  it('routes with the routes of the application, and reloads on the same URL', () => {
    const router = TestBed.inject(Router);
    expect(router.config).toEqual(SCORE_WEBAPP_ROUTES);
    expect(router.onSameUrlNavigation).toBe('reload');
  });

  it('titles the pages with the strategy of the application', () => {
    expect(TestBed.inject(TitleStrategy)).toBeInstanceOf(AppTitleStrategy);
  });

  it('never reuses a route, so a page opened again starts again', () => {
    const strategy = TestBed.inject(RouteReuseStrategy);
    const route = {} as any;
    expect(strategy.shouldReuseRoute(route, route)).toBe(false);
  });

  it('has the two HTTP interceptors, the one of the credentials first', () => {
    const interceptors = TestBed.inject(HTTP_INTERCEPTORS);
    expect(interceptors.map(i => i.constructor)).toEqual([XhrInterceptor, ErrorAlertInterceptor]);
  });

  it('has translation and the stomp client', () => {
    expect(TestBed.inject(TranslateService)).toBeTruthy();
    expect(TestBed.inject(RxStompService)).toBeTruthy();
  });
});
