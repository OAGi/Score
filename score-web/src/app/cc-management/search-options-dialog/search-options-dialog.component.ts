import { Component, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import {MAT_DIALOG_DATA, MatDialogRef, MatDialogClose} from '@angular/material/dialog';
import {SearchOptions} from './domain/search-options';
import {SearchOptionsService} from './domain/search-options-service';
import { DialogPageComponent } from '../../common/dialog-page/dialog-page.component';
import {MatCheckbox} from '@angular/material/checkbox';
import { FormsModule } from '@angular/forms';
import {MatButton} from '@angular/material/button';
import {MatIcon} from '@angular/material/icon';

@Component({
    selector: 'score-search-options-dialog',
    templateUrl: './search-options-dialog.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    styleUrls: ['./search-options-dialog.component.css'],
    imports: [DialogPageComponent, MatCheckbox, FormsModule, MatButton, MatIcon, MatDialogClose]
})
export class SearchOptionsDialogComponent implements OnInit {
  dialogRef = inject<MatDialogRef<SearchOptionsDialogComponent>>(MatDialogRef);
  private service = inject(SearchOptionsService);
  data = inject(MAT_DIALOG_DATA);

  options: SearchOptions;

  ngOnInit(): void {
    this.options = this.service.loadOptions();
  }

  onNoClick(): void {
    this.dialogRef.close();
  }

  onClick(): void {
    this.service.saveOptions(this.options);
    this.dialogRef.close();
  }
}
