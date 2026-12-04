import './polyfills';

import { bootstrapApplication } from '@angular/platform-browser';
import { enableProdMode } from '@angular/core';
import { environment } from './environments/environment';
import { appConfig } from './app/app.config';
import { ScoreWebComponent } from './app/score-web.component';

if (environment.production) {
  enableProdMode();
}

bootstrapApplication(ScoreWebComponent, appConfig)
  .catch(err => console.log(err));
