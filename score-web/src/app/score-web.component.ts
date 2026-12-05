import { Component, DoCheck, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import { AuthService } from './authentication/auth.service';
import { Router, RouterOutlet } from '@angular/router';
import { NavbarComponent } from './basis/navbar/navbar.component';
import { FooterComponent } from './basis/footer/footer.component';
import WebFont from 'webfontloader';
import { MatIconRegistry } from '@angular/material/icon';
import { MatSnackBar } from '@angular/material/snack-bar';
import { DomSanitizer } from '@angular/platform-browser';
import { WebPageInfoService } from './basis/basis.service';
import { environment } from '../environments/environment';

const EXPORT_NOTES_ICON = `<svg xmlns="http://www.w3.org/2000/svg" height="48" viewBox="0 96 960 960" width="48"><path d="m661 920 117-117v99h30V752H658v30h99L640 899l21 21Zm-481 16q-24.75 0-42.375-17.625T120 876V276q0-24.75 17.625-42.375T180 216h600q24.75 0 42.375 17.625T840 276v329q-14-8-29.5-13t-30.5-8V276H180v600h309q4 16 9.023 31.172Q503.045 922.345 510 936H180Zm0-107v47-600 308-4 249Zm100-53h211q4-16 9-31t13-29H280v60Zm0-170h344q14-7 27-11.5t29-8.5v-40H280v60Zm0-170h400v-60H280v60Zm452.5 579q-77.5 0-132.5-55.5T545 828q0-78.435 54.99-133.718Q654.98 639 733 639q77 0 132.5 55.282Q921 749.565 921 828q0 76-55.5 131.5t-133 55.5Z"/></svg>`;

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [RouterOutlet, NavbarComponent, FooterComponent],
  selector: 'score-web',
  styleUrl: './score-web.component.css',
  templateUrl: './score-web.component.html'
})
export class ScoreWebComponent implements OnInit, DoCheck {
  private auth = inject(AuthService);
  private router = inject(Router);
  private matIconRegistry = inject(MatIconRegistry);
  private snackBar = inject(MatSnackBar);
  private sanitizer = inject(DomSanitizer);
  webPageInfoService = inject(WebPageInfoService);

  private wasAuthenticated = false;


  constructor() {
    const matIconRegistry = this.matIconRegistry;
    const sanitizer = this.sanitizer;


    matIconRegistry.addSvgIconLiteral('export_notes', sanitizer.bypassSecurityTrustHtml(EXPORT_NOTES_ICON));
  }

  ngOnInit(): void {
    WebFont.load({
      google: {
        families: ['Roboto']
      }
    });

    this.wasAuthenticated = this.auth.isAuthenticated();
  }

  ngDoCheck(): void {
    const isAuthenticated = this.auth.isAuthenticated();
    if (this.wasAuthenticated && !isAuthenticated &&
      !this.auth.isLogoutInProgress() && this.shouldRedirectToLogin()) {
      const token = this.auth.getUserToken();
      if (token?.enabled === false && !!token.authentication && token.username !== 'unknown') {
        // The account was disabled while signed in: it is not a sign-out, so send it to the disabled page.
        this.router.navigate(['/disabled']);
        this.wasAuthenticated = isAuthenticated;
        return;
      }
      this.snackBar.open('Authentication required', '', {
        duration: 3000,
      });
      this.auth.redirectToLogin(this.router.url);
    }
    this.wasAuthenticated = isAuthenticated;
  }

  isAuthenticated() {
    return this.auth.isAuthenticated();
  }

  /** True on the screens (errors) that fill the page by themselves, without the navbar and the footer. */
  isFullScreen(): boolean {
    let route = this.router.routerState.snapshot.root;
    while (route.firstChild) {
      route = route.firstChild;
    }
    return route.data['fullScreen'] === true;
  }

  private shouldRedirectToLogin(): boolean {
    const currentUrl = this.router.url || '';
    return !currentUrl.startsWith('/' + environment.loginPath) &&
      !currentUrl.startsWith('/' + environment.logoutPath) &&
      !currentUrl.startsWith('/join') &&
      !currentUrl.startsWith('/pending') &&
      !currentUrl.startsWith('/disabled') &&
      !currentUrl.startsWith('/service-unavailable');
  }

}
