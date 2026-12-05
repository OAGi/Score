import { Component, HostListener, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import { Location } from '@angular/common';
import { ActivatedRoute, ParamMap, Router } from '@angular/router';
import { switchMap } from 'rxjs/operators';
import { ContextCategoryService } from '../domain/context-category.service';
import { ContextCategoryDetails } from '../domain/context-category';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { hashCode } from '../../../common/utility';
import { ContextScheme } from '../../context-scheme/domain/context-scheme';
import { ConfirmDialogService } from '../../../common/confirm-dialog/confirm-dialog.service';
import { Title } from '@angular/platform-browser';
import { setAppTitleIfPresent } from '../../../common/app-title.strategy';
import { DetailPageComponent } from '../../../common/detail-page/detail-page.component';
import { DetailCardComponent } from '../../../common/detail-card/detail-card.component';
import { MatFormField, MatLabel } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { FormsModule } from '@angular/forms';
import { MatButton } from '@angular/material/button';
import { ContextCategoryListComponent } from '../context-category-list/context-category-list.component';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DetailPageComponent, DetailCardComponent, MatFormField, MatLabel, MatInput, FormsModule, MatButton],
  selector: 'score-context-category-detail',
  styleUrl: './context-category-detail.component.css',
  templateUrl: './context-category-detail.component.html'
})
export class ContextCategoryDetailComponent implements OnInit {
  private service = inject(ContextCategoryService);
  private location = inject(Location);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private snackBar = inject(MatSnackBar);
  private dialog = inject(MatDialog);
  private confirmDialogService = inject(ConfirmDialogService);
  private titleService = inject(Title);

  title = 'Edit Context Category';
  contextCategory: ContextCategoryDetails;
  hashCode;
  contextSchemes: ContextScheme[];

  ngOnInit() {
    this.contextCategory = new ContextCategoryDetails();

    this.route.paramMap.pipe(
      switchMap((params: ParamMap) =>
        this.service.getContextCategoryDetails(params.get('id')))
    ).subscribe(contextCategory => {

      if (!contextCategory) {
        this.redirectToContextCategoryList();
        return;
      }

      this.hashCode = hashCode(contextCategory);
      this.contextCategory = contextCategory;
      setAppTitleIfPresent(this.titleService, this.contextCategory.name, 'Context Category');
    }, err => {
      if (err.status === 404) {
        this.redirectToContextCategoryList();
        return;
      }

      const errorMessage = (err.status === 403) ?
        'You do not have access permission.' : 'Something\'s wrong.';
      this.snackBar.open(errorMessage, '', {
        duration: 3000
      });
      this.router.navigateByUrl('/context_management/context_category');
    });
  }

  private redirectToContextCategoryList() {
    this.snackBar.open('The requested context category is unavailable.', '', {
      duration: 3000
    });
    this.router.navigateByUrl('/context_management/context_category');
  }

  isChanged() {
    return this.hashCode !== hashCode(this.contextCategory);
  }

  isDisabled(contextCategory: ContextCategoryDetails) {
    return contextCategory.name === undefined || contextCategory.name === '';
  }

  back() {
    this.location.back();
  }

  @HostListener('document:keydown', ['$event'])
  handleKeyboardEvent($event: KeyboardEvent) {
    const charCode = $event.key?.toLowerCase();

    // Handle 'Ctrl/Command+S'
    const metaOrCtrlKeyPressed = $event.metaKey || $event.ctrlKey;
    if (metaOrCtrlKeyPressed && charCode === 's') {
      $event.preventDefault();
      $event.stopPropagation();

      this.update();
    }
  }

  get updateDisabled(): boolean {
    return !this.isChanged() || this.isDisabled(this.contextCategory);
  }

  update() {
    if (this.updateDisabled) {
      return;
    }

    this.service.update(this.contextCategory).subscribe(_ => {
      this.hashCode = hashCode(this.contextCategory);
      setAppTitleIfPresent(this.titleService, this.contextCategory.name, 'Context Category');
      this.snackBar.open('Updated', '', {
        duration: 3000,
      });
      this.router.navigateByUrl('/context_management/context_category');
    });
  }

  openDialogContextCategory(listDisplayed: string[]) {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'The context category cannot be deleted!';
    dialogConfig.data.content = [
      'The context schemes with the following IDs depend on it. They need to be deleted first.'
    ];
    dialogConfig.data.list = listDisplayed;

    this.confirmDialogService.open(dialogConfig).afterClosed().subscribe(_ => {});
  }

  openDialogContextCategoryDiscard() {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Discard Context Category?';
    dialogConfig.data.content = [
      'Are you sure you want to discard the context category?',
      'The context category will be permanently removed.'
    ];
    dialogConfig.data.action = 'Discard';

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (result) {
          this.service.delete(this.contextCategory.contextCategoryId).subscribe(_ => {
            this.snackBar.open('Discarded', '', {
              duration: 3000,
            });
            this.router.navigateByUrl('/context_management/context_category');
          });
        }
      });
  }

  discard() {
    this.service.getContextSchemeFromCategoryId(this.contextCategory.contextCategoryId).subscribe(value => {
      this.contextSchemes = value;
      if (this.contextSchemes.length > 0) {
        const listDisplayed = [];
        this.contextSchemes.forEach(contextScheme => {
          listDisplayed.push(contextScheme.guid);
        });
        // change of the list in order to get displayed by the snackbar, replace all the global comas by newlines
        const displayedList: string = listDisplayed.toString().replace(/,/g, ',\n ');

        this.openDialogContextCategory(listDisplayed);
      } else {
        this.openDialogContextCategoryDiscard();
      }
    });
  }

}
