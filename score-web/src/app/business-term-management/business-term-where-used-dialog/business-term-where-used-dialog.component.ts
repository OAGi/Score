import { ChangeDetectionStrategy, Component, computed, inject, OnInit, signal, ViewEncapsulation } from '@angular/core';
import { MAT_DIALOG_DATA } from '@angular/material/dialog';
import { finalize } from 'rxjs/operators';
import { BusinessContextSummary } from '../../context-management/business-context/domain/business-context';
import { ReleaseSummary } from '../../release-management/domain/release';
import { BusinessTermUsage } from '../domain/business-term';
import { BusinessTermService } from '../domain/business-term.service';
import { DialogPageComponent } from '../../common/dialog-page/dialog-page.component';
import { MatProgressBar } from '@angular/material/progress-bar';
import { MatCardContent } from '@angular/material/card';
import { MatDivider } from '@angular/material/divider';
import { SearchBarComponent } from '../../common/search-bar/search-bar.component';
import { matchesName } from '../../common/list-search/name-search';
import { BranchSelectorComponent } from '../../common/branch-selector/branch-selector.component';
import { BusinessContextSelectorComponent } from '../../common/business-context-selector/business-context-selector.component';
import { BusinessTermUsageTreeComponent } from '../business-term-usage-tree/business-term-usage-tree.component';

export interface BusinessTermWhereUsedDialogData {
  businessTermId: number;
  businessTerm: string;
  /** Branches and business contexts chosen from the start (those that none of the BIEs has are left out); none keeps every BIE. */
  releaseIds?: number[];
  businessContextIds?: number[];
}

/** The BIEs that a business term is assigned to: the tree of each, as in the BIE editor, down to the assigned nodes. */
@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  encapsulation: ViewEncapsulation.None,
  imports: [DialogPageComponent, MatProgressBar, MatCardContent, MatDivider, SearchBarComponent, BranchSelectorComponent, BusinessContextSelectorComponent, BusinessTermUsageTreeComponent],
  selector: 'score-business-term-where-used-dialog',
  styleUrl: './business-term-where-used-dialog.component.css',
  templateUrl: './business-term-where-used-dialog.component.html'
})
export class BusinessTermWhereUsedDialogComponent implements OnInit {
  private service = inject(BusinessTermService);
  readonly data = inject<BusinessTermWhereUsedDialogData>(MAT_DIALOG_DATA);

  readonly usages = signal<BusinessTermUsage[]>([]);
  readonly loading = signal(true);
  readonly searchText = signal('');
  readonly appliedSearchText = signal('');
  readonly initialAdvancedSearch = signal(false);

  /** The branches (releases) that the BIEs are of, to choose from; none chosen by default, which keeps every BIE. */
  readonly releases = computed(() => {
    const byId = new Map<number, ReleaseSummary>();
    this.usages().forEach(usage => byId.set(usage.releaseId,
      { releaseId: usage.releaseId, releaseNum: usage.releaseNum, state: '', workingRelease: false }));
    return [...byId.values()].sort((a, b) => b.releaseNum.localeCompare(a.releaseNum, undefined, { numeric: true }));
  });
  readonly selectedReleases = signal<ReleaseSummary[]>([]);

  /** The business contexts that the BIEs have, to choose from; none chosen by default, which keeps every BIE. */
  readonly businessContexts = computed(() => {
    const byId = new Map<number, BusinessContextSummary>();
    this.usages().forEach(usage => (usage.businessContexts ?? []).forEach(c => byId.set(c.businessContextId, c)));
    return [...byId.values()].sort((a, b) => a.name.localeCompare(b.name));
  });
  readonly selectedContexts = signal<BusinessContextSummary[]>([]);
  readonly selectedContextIds = computed(() => this.selectedContexts().map(c => c.businessContextId));

  /** The BIEs of one of the chosen branches that have one of the chosen business contexts and match the submitted search text on the root or an assigned node; a choice that is none keeps all. */
  readonly shownUsages = computed(() => {
    const releases = new Set(this.selectedReleases().map(r => r.releaseId));
    const contexts = new Set(this.selectedContexts().map(c => c.businessContextId));
    const query = this.appliedSearchText().trim();
    return this.usages().filter(usage =>
      (releases.size === 0 || releases.has(usage.releaseId))
      && (contexts.size === 0 || (usage.businessContexts ?? []).some(c => contexts.has(c.businessContextId)))
      && (!query
        || matchesName(query, usage.displayName, usage.propertyTerm)
        || (usage.nodes ?? []).some(node => matchesName(query, node.displayName, node.name))));
  });

  onSearch(): void {
    this.appliedSearchText.set(this.searchText());
  }

  get title(): string {
    if (this.loading()) {
      return 'Where Used';
    }
    const count = this.shownUsages().length;
    return count ? 'Where Used: ' + count + ' BIE' + (count === 1 ? '' : 's') : 'Nothing found';
  }

  ngOnInit(): void {
    this.service.getBusinessTermUsages(this.data.businessTermId).pipe(
      finalize(() => this.loading.set(false))
    ).subscribe(usages => {
      this.usages.set(usages);
      const releaseIds = new Set(this.data.releaseIds ?? []);
      const contextIds = new Set(this.data.businessContextIds ?? []);
      this.selectedReleases.set(this.releases().filter(r => releaseIds.has(r.releaseId)));
      this.selectedContexts.set(this.businessContexts().filter(c => contextIds.has(c.businessContextId)));
      this.initialAdvancedSearch.set(this.selectedContexts().length > 0);
    });
  }
}
