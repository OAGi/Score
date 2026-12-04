import { Component, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import { Location } from '@angular/common';
import { ActivatedRoute, Router } from '@angular/router';
import { ContextCategoryService } from '../domain/context-category.service';
import { ContextCategoryDetails } from '../domain/context-category';
import { MatSnackBar } from '@angular/material/snack-bar';
import { DetailPageComponent } from '../../../common/detail-page/detail-page.component';
import { DetailCardComponent } from '../../../common/detail-card/detail-card.component';
import { MatFormField, MatLabel } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { FormsModule } from '@angular/forms';
import { MatButton } from '@angular/material/button';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DetailPageComponent, DetailCardComponent, MatFormField, MatLabel, MatInput, FormsModule, MatButton],
  selector: 'score-context-category-create',
  styleUrl: './context-category-create.component.css',
  templateUrl: './context-category-create.component.html'
})
export class ContextCategoryCreateComponent implements OnInit {
  private service = inject(ContextCategoryService);
  private location = inject(Location);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private snackBar = inject(MatSnackBar);

  title = 'Create Context Category';
  contextCategory: ContextCategoryDetails;

  ngOnInit() {
    this.contextCategory = new ContextCategoryDetails();
  }

  isDisabled(contextCategory: ContextCategoryDetails) {
    return contextCategory.name === undefined || contextCategory.name === '';
  }

  back() {
    this.location.back();
  }

  create() {
    this.service.create(this.contextCategory.name, this.contextCategory.description).subscribe(_ => {
      this.snackBar.open('Created', '', {
        duration: 3000,
      });
      this.router.navigateByUrl('/context_management/context_category');
    });
  }

}
