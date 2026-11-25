import { Component, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import {DomSanitizer, SafeHtml} from '@angular/platform-browser';
import {CcNodeService} from '../domain/core-component-node.service';
import {switchMap} from 'rxjs/operators';
import {ActivatedRoute, ParamMap, Router} from '@angular/router';
import {PlantUmlService} from '../../common/plantuml-diagram/plantuml.service';
import {PreferencesInfo} from '../../settings-management/settings-preferences/domain/preferences';
import {AuthService} from '../../authentication/auth.service';
import {SettingsPreferencesService} from '../../settings-management/settings-preferences/domain/settings-preferences.service';
import {forkJoin} from 'rxjs';
import {MatProgressSpinner} from '@angular/material/progress-spinner';
import {MatTabGroup, MatTab} from '@angular/material/tabs';
import { ReplaceAllPipe } from '../../common/utility';

@Component({
    selector: 'score-cc-plantuml-diagram',
    templateUrl: './cc-plantuml-diagram.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    styleUrls: ['./cc-plantuml-diagram.component.css'],
    imports: [MatProgressSpinner, MatTabGroup, MatTab, ReplaceAllPipe]
})
export class CcPlantumlDiagramComponent implements OnInit {
  private ccService = inject(CcNodeService);
  private plantUmlService = inject(PlantUmlService);
  private auth = inject(AuthService);
  private preferencesService = inject(SettingsPreferencesService);
  private router = inject(Router);
  private route = inject(ActivatedRoute);
  private sanitizer = inject(DomSanitizer);

  loading: boolean = false;
  manifestId: number;

  preferencesInfo: PreferencesInfo;

  get browserMode(): boolean {
    if (!this.preferencesInfo) {
      return false;
    }

    return this.preferencesInfo.viewSettingsInfo.pageSettings.browserViewMode;
  }

  public plantUmlTxt: string;
  public sanitizedSvgContent: SafeHtml;

  ngOnInit() {
    this.loading = true;

    forkJoin([
      this.preferencesService.load(this.auth.getUserToken())
    ]).subscribe(([preferencesInfo]) => {
      this.preferencesInfo = preferencesInfo;

      this.route.paramMap.pipe(
          switchMap((params: ParamMap) => {
            this.manifestId = parseInt(params.get('manifestId'), 10);
            return this.ccService.getAsccpNodePlantUml(this.manifestId, {
              asccpLinkTemplate: '/core_component' + (this.browserMode ? '/browser' : '') + '/asccp/{manifestId}/plantuml',
              bccpLinkTemplate: '/core_component/bccp/{manifestId}'
            });
          }))
          .subscribe(resp => {

            this.plantUmlTxt = resp.text;
            this.plantUmlService.getDiagram(resp.encodedText, 'svg').subscribe(resp => {

              const reader = new FileReader();
              reader.onload = () => {
                const svgContent = reader.result as string;
                this.sanitizedSvgContent = this.sanitizer.bypassSecurityTrustHtml(svgContent);
              };
              reader.readAsText(resp.body);
            });

            this.loading = false;
          }, err => {
            this.loading = false;
          });
    });
  }
}
