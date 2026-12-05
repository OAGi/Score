import {
  AfterViewInit,
  ChangeDetectionStrategy,
  ChangeDetectorRef,
  Component,
  ElementRef,
  NgZone,
  OnDestroy,
  OnInit,
  ViewChild,
  inject,
} from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef, MatDialogClose } from '@angular/material/dialog';
import { BusinessContextValue } from '../domain/business-context';
import { ContextSchemeSummary, ContextSchemeValueListRequest, ContextSchemeValueSummary } from '../../context-scheme/domain/context-scheme';
import { ContextSchemeService } from '../../context-scheme/domain/context-scheme.service';
import { hashCode } from '../../../common/utility';
import { forkJoin, ReplaySubject } from 'rxjs';
import { ContextCategoryService } from '../../context-category/domain/context-category.service';
import { ContextCategorySummary } from '../../context-category/domain/context-category';
import { PageRequest } from '../../../basis/basis';
import { FormControl, FormsModule, ReactiveFormsModule } from '@angular/forms';
import { finalize } from 'rxjs/operators';
import { DialogPageComponent } from '../../../common/dialog-page/dialog-page.component';
import { MatCard, MatCardContent } from '@angular/material/card';
import { MatFormField, MatLabel } from '@angular/material/form-field';
import { MatSelect } from '@angular/material/select';
import { MatOption } from '@angular/material/autocomplete';
import { MatSelectSearchComponent } from 'ngx-mat-select-search';
import { MatInput } from '@angular/material/input';
import { MatTooltip } from '@angular/material/tooltip';
import { MatButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';
import { AsyncPipe } from '@angular/common';

const SCROLL_EPSILON = 4;

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DialogPageComponent, MatCard, MatCardContent, MatFormField, MatLabel, MatSelect, FormsModule, MatOption, MatSelectSearchComponent, ReactiveFormsModule, MatInput, MatTooltip, MatButton, MatDialogClose, MatIcon, AsyncPipe],
  selector: 'score-business-context-value-dialog',
  styleUrl: './business-context-value-dialog.component.css',
  templateUrl: './business-context-value-dialog.component.html'
})
export class BusinessContextValueDialogComponent implements OnInit, AfterViewInit, OnDestroy {
  dialogRef = inject<MatDialogRef<BusinessContextValueDialogComponent>>(MatDialogRef);
  private contextCategoryService = inject(ContextCategoryService);
  private contextSchemeService = inject(ContextSchemeService);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly ngZone = inject(NgZone);
  businessContextValue = inject<BusinessContextValue>(MAT_DIALOG_DATA);

  @ViewChild('cardsWrapper') cardsWrapper?: ElementRef<HTMLDivElement>;

  isLoading;
  isAddAction;
  actionName;
  hashCode;

  canScrollLeft = false;
  canScrollRight = false;

  private resizeObserver?: ResizeObserver;

  contextCategoryList: ContextCategorySummary[] = [];
  contextCategoryListFilterCtrl: FormControl = new FormControl();
  filteredContextCategoryList: ReplaySubject<ContextCategorySummary[]> = new ReplaySubject<ContextCategorySummary[]>(1);

  contextSchemeList: ContextSchemeSummary[] = [];
  contextSchemeListFilterCtrl: FormControl = new FormControl();
  filteredContextSchemeList: ReplaySubject<ContextSchemeSummary[]> = new ReplaySubject<ContextSchemeSummary[]>(1);

  contextSchemeValueList: ContextSchemeValueSummary[] = [];
  contextSchemeValueListFilterCtrl: FormControl = new FormControl();
  filteredContextSchemeValueList: ReplaySubject<ContextSchemeValueSummary[]> = new ReplaySubject<ContextSchemeValueSummary[]>(1);

  get contextCategory(): ContextCategorySummary {
    if (this.businessContextValue.contextCategoryId) {
      for (const contextCategory of this.contextCategoryList) {
        if (contextCategory.contextCategoryId === this.businessContextValue.contextCategoryId) {
          return contextCategory;
        }
      }
    }
    return new ContextCategorySummary();
  }

  get contextScheme(): ContextSchemeSummary {
    if (this.businessContextValue.contextCategoryId &&
      this.businessContextValue.contextSchemeId) {

      for (const contextScheme of this.contextSchemeList) {
        if (contextScheme.contextCategory.contextCategoryId === this.businessContextValue.contextCategoryId &&
          contextScheme.contextSchemeId === this.businessContextValue.contextSchemeId) {
          return contextScheme;
        }
      }
    }
    return new ContextSchemeSummary();
  }

  get contextSchemeValue(): ContextSchemeValueSummary {
    if (this.businessContextValue.contextCategoryId &&
      this.businessContextValue.contextSchemeId &&
      this.businessContextValue.contextSchemeValueId) {

      for (const contextSchemeValue of this.contextSchemeValueList) {
        if (contextSchemeValue.contextSchemeId === this.businessContextValue.contextSchemeId &&
          contextSchemeValue.contextSchemeValueId === this.businessContextValue.contextSchemeValueId) {
          return contextSchemeValue;
        }
      }
    }
    return new ContextSchemeValueSummary();
  }

  onClick(): void {
    this.dialogRef.close(this.businessContextValue);
  }

  isChanged() {
    return this.hashCode !== hashCode(this.businessContextValue);
  }

  ngOnInit() {
    this.isAddAction = (this.businessContextValue.guid === undefined);
    if (this.isAddAction) {
      this.actionName = 'Add';
    } else {
      this.actionName = 'Edit';
    }

    const contextSchemeValueListRequest = new ContextSchemeValueListRequest();
    contextSchemeValueListRequest.page = new PageRequest(
      undefined, 'asc', -1, -1);

    this.isLoading = true;
    forkJoin([
      this.contextCategoryService.getContextCategorySummaries(),
      this.contextSchemeService.getContextSchemeSummaries(),
      this.contextSchemeService.getContextSchemeValueSummaries()
    ]).pipe(finalize(() => {
      this.isLoading = false;
    })).subscribe(([contextCategories, contextSchemes, contextSchemeValues]) => {
      this.contextCategoryList = contextCategories;
      this.resetCtxCategories();

      this.contextSchemeList = contextSchemes;
      this.resetCtxSchemes();

      this.contextSchemeValueList = contextSchemeValues;
      this.resetCtxSchemeValues();

      this.hashCode = hashCode(this.businessContextValue);
    });

    this.contextCategoryListFilterCtrl.valueChanges
      .subscribe(() => {
        this.filterCtxCategories();
      });

    this.contextSchemeListFilterCtrl.valueChanges
      .subscribe(() => {
        this.filterCtxSchemes();
      });

    this.contextSchemeValueListFilterCtrl.valueChanges
      .subscribe(() => {
        this.filterCtxSchemeValues();
      });
  }

  ngAfterViewInit(): void {
    const wrapper = this.cardsWrapper?.nativeElement;
    if (wrapper && typeof ResizeObserver !== 'undefined') {
      this.resizeObserver = new ResizeObserver(() => {
        this.ngZone.run(() => this.updateScrollState());
      });
      this.resizeObserver.observe(wrapper);
    }
    this.scheduleScrollUpdate();
  }

  ngOnDestroy(): void {
    this.resizeObserver?.disconnect();
  }

  onScroll(): void {
    this.updateScrollState();
  }

  scrollByCard(direction: -1 | 1): void {
    const wrapper = this.cardsWrapper?.nativeElement;
    if (!wrapper) {
      return;
    }
    const firstSlide = wrapper.querySelector('.card-slide') as HTMLElement | null;
    const track = wrapper.querySelector('.value-cards') as HTMLElement | null;
    const gap = track && typeof getComputedStyle === 'function'
      ? parseFloat(getComputedStyle(track).columnGap || '0') || 0
      : 0;
    const step = (firstSlide?.offsetWidth || wrapper.clientWidth) + gap;
    if (typeof wrapper.scrollBy === 'function') {
      wrapper.scrollBy({ left: direction * step, behavior: 'smooth' });
    } else {
      wrapper.scrollLeft += direction * step;
    }
  }

  updateScrollState(): void {
    const wrapper = this.cardsWrapper?.nativeElement;
    if (!wrapper) {
      return;
    }
    const maxScrollLeft = wrapper.scrollWidth - wrapper.clientWidth;
    const nextLeft = wrapper.scrollLeft > SCROLL_EPSILON;
    const nextRight = maxScrollLeft > SCROLL_EPSILON && wrapper.scrollLeft < maxScrollLeft - SCROLL_EPSILON;
    if (nextLeft !== this.canScrollLeft || nextRight !== this.canScrollRight) {
      this.canScrollLeft = nextLeft;
      this.canScrollRight = nextRight;
      this.cdr.markForCheck();
    }
  }

  private scheduleScrollUpdate(): void {
    const run = () => {
      this.ngZone.run(() => this.updateScrollState());
    };
    if (typeof requestAnimationFrame === 'function') {
      requestAnimationFrame(run);
    } else {
      setTimeout(run, 0);
    }
  }

  filterCtxCategories() {
    let search = this.contextCategoryListFilterCtrl.value;
    if (!search) {
      this.filteredContextCategoryList.next(this.contextCategoryList.slice());
      return;
    } else {
      search = search.toLowerCase();
    }
    this.filteredContextCategoryList.next(
      this.contextCategoryList.filter(contextCategory => contextCategory.name.toLowerCase().indexOf(search) > -1)
    );
  }

  private schemesInScope(): ContextSchemeSummary[] {
    return this.contextSchemeList
      .filter(e => e.contextCategory.contextCategoryId === this.businessContextValue.contextCategoryId);
  }

  private valuesInScope(): ContextSchemeValueSummary[] {
    return this.contextSchemeValueList
      .filter(e => e.contextSchemeId === this.businessContextValue.contextSchemeId);
  }

  filterCtxSchemes() {
    let search = this.contextSchemeListFilterCtrl.value;
    if (!search) {
      this.filteredContextSchemeList.next(this.schemesInScope());
      return;
    } else {
      search = search.toLowerCase();
    }
    this.filteredContextSchemeList.next(
      this.schemesInScope().filter(contextScheme =>
        contextScheme.schemeName.toLowerCase().indexOf(search) > -1 ||
        contextScheme.schemeId.toLowerCase().indexOf(search) > -1 ||
        contextScheme.schemeAgencyId.toLowerCase().indexOf(search) > -1)
    );
  }

  filterCtxSchemeValues() {
    let search = this.contextSchemeValueListFilterCtrl.value;
    if (!search) {
      this.filteredContextSchemeValueList.next(this.valuesInScope());
      return;
    } else {
      search = search.toLowerCase();
    }
    // Meaning is optional, so a value can have none.
    this.filteredContextSchemeValueList.next(
      this.valuesInScope().filter(contextSchemeValue =>
        contextSchemeValue.value.toLowerCase().indexOf(search) > -1 ||
        (contextSchemeValue.meaning ?? '').toLowerCase().indexOf(search) > -1)
    );
  }

  resetCtxCategories() {
    this.filteredContextCategoryList.next(this.contextCategoryList.slice());
  }

  resetCtxSchemes() {
    this.filteredContextSchemeList.next(this.schemesInScope());
  }

  resetCtxSchemeValues() {
    this.filteredContextSchemeValueList.next(this.valuesInScope());
  }

  isDisabled() {
    return (this.businessContextValue.contextSchemeValue === undefined || this.businessContextValue.contextSchemeValue === '');
  }

  onCtxCategoryChange() {
    this.businessContextValue.contextCategoryName = this.contextCategory.name;
    this.businessContextValue.contextSchemeId = undefined;
    this.resetCtxSchemes();
    this.businessContextValue.contextSchemeValue = undefined;
    this.resetCtxSchemeValues();
  }

  onCtxSchemeChange() {
    this.businessContextValue.contextSchemeName = this.contextScheme.schemeName;
    this.businessContextValue.contextSchemeValue = undefined;
    this.resetCtxSchemeValues();
  }

  onCtxSchemeValueChange() {
    this.businessContextValue.contextSchemeValue = this.contextSchemeValue.value;
    this.businessContextValue.contextSchemeValueMeaning = this.contextSchemeValue.meaning;
  }
}
