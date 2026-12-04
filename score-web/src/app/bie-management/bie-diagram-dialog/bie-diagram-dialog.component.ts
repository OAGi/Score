import { Component, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import { Clipboard } from '@angular/cdk/clipboard';
import { DomSanitizer, SafeHtml } from '@angular/platform-browser';
import { BieListService } from '../bie-list/domain/bie-list.service';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { PlantUmlService } from '../../common/plantuml-diagram/plantuml.service';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinner } from '@angular/material/progress-spinner';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTabGroup, MatTab } from '@angular/material/tabs';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatIconButtonSizesModule } from 'mat-icon-button-sizes';
import { DialogPageComponent } from '../../common/dialog-page/dialog-page.component';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [
    DialogPageComponent,
    MatButtonModule,
    MatIconModule,
    MatIconButtonSizesModule,
    MatProgressSpinner,
    MatTabGroup,
    MatTab,
    MatTooltipModule,
  ],
  selector: 'score-bie-diagram-dialog',
  styleUrl: './bie-diagram-dialog.component.css',
  templateUrl: './bie-diagram-dialog.component.html'
})
export class BieDiagramDialogComponent implements OnInit {
  dialogRef = inject<MatDialogRef<BieDiagramDialogComponent>>(MatDialogRef);
  private service = inject(BieListService);
  private plantUmlService = inject(PlantUmlService);
  private sanitizer = inject(DomSanitizer);
  private clipboard = inject(Clipboard);
  private snackBar = inject(MatSnackBar);
  data = inject(MAT_DIALOG_DATA);

  loading: boolean = false;
  topLevelAsbiepId: number;

  public plantUmlTxt: string;
  public plantUmlLines: string[] = [];
  public sanitizedSvgContent: SafeHtml;

  constructor() {
    this.topLevelAsbiepId = this.data.topLevelAsbiepId;
  }

  ngOnInit() {
    this.loading = true;

    this.service.getPlantUml(this.topLevelAsbiepId, {
      topLevelAsbiepLinkTemplate: '/profile_bie/{topLevelAsbiepId}'
    }).subscribe(resp => {

      this.plantUmlTxt = resp.text;
      this.plantUmlLines = (resp.text ?? '').split(/\r?\n/).map(line => line.replace(/\t/g, '   '));
      this.plantUmlService.getDiagram(resp.encodedText, 'svg').subscribe(diagramResp => {

        const reader = new FileReader();
        reader.onload = () => {
          const svgContent = reader.result as string;
          this.sanitizedSvgContent = this.sanitizer.bypassSecurityTrustHtml(svgContent);
        };
        reader.readAsText(diagramResp.body);
      });

      this.loading = false;
    }, err => {
      this.loading = false;
    });
  }

  copyPlantUml(): void {
    if (!this.plantUmlTxt) {
      return;
    }
    if (this.clipboard.copy(this.plantUmlTxt)) {
      this.snackBar.open('Copied to clipboard', '', {
        duration: 3000,
      });
    } else {
      this.snackBar.open('Could not copy. Please select the text and copy it.', '', {
        duration: 3000,
      });
    }
  }
}
