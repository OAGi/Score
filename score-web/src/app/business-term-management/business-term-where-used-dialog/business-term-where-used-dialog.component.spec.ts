import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA } from '@angular/material/dialog';
import { of, Subject } from 'rxjs';
import { BusinessTermUsage } from '../domain/business-term';
import { BusinessTermService } from '../domain/business-term.service';
import { BusinessTermWhereUsedDialogComponent } from './business-term-where-used-dialog.component';

const DIR = 'src/app/business-term-management/business-term-where-used-dialog/business-term-where-used-dialog.component';

function usage(id: number, when: string, state = 'WIP'): BusinessTermUsage {
  return {
    topLevelAsbiepId: id, propertyTerm: 'Purchase Order', version: '1.0', state, releaseId: 12, releaseNum: '10.12',
    owner: { userId: 1, loginId: 'owner', username: 'Owner' } as any,
    lastUpdated: { who: { userId: 2, loginId: 'updater', username: 'Updater' } as any, when: new Date(when) },
    businessContexts: [],
    nodes: []
  };
}

describe('BusinessTermWhereUsedDialogComponent', () => {
  let getUsages: ReturnType<typeof vi.fn>;

  function create(usages: BusinessTermUsage[] | Subject<BusinessTermUsage[]> = [], chosen: object = {}): BusinessTermWhereUsedDialogComponent {
    getUsages = vi.fn(() => Array.isArray(usages) ? of(usages) : usages);
    TestBed.configureTestingModule({
      providers: [
        { provide: BusinessTermService, useValue: { getBusinessTermUsages: getUsages } },
        { provide: MAT_DIALOG_DATA, useValue: { businessTermId: 5, businessTerm: 'Order Number', ...chosen } },
      ]
    });
    return TestBed.runInInjectionContext(() => new BusinessTermWhereUsedDialogComponent());
  }

  afterEach(() => TestBed.resetTestingModule());

  // ----- the business context selector -----

  const ctx = (id: number, name: string) => ({ businessContextId: id, guid: 'g' + id, name });
  const withContexts = (id: number, ...contexts: ReturnType<typeof ctx>[]) => ({ ...usage(id, '2026-01-0' + id + 'T00:00:00'), businessContexts: contexts });

  it('offers the business contexts of all the BIEs once each, by name, and keeps every BIE until one is chosen', () => {
    const retail = ctx(1, 'Retail');
    const eu = ctx(2, 'EU');
    const dialog = create([withContexts(1, retail, eu), withContexts(2, retail), withContexts(3)]);
    dialog.ngOnInit();

    expect(dialog.businessContexts().map(c => c.name)).toEqual(['EU', 'Retail']);
    expect(dialog.selectedContexts()).toEqual([]);
    expect(dialog.shownUsages().length).toBe(3);
    expect(dialog.title).toBe('Where Used: 3 BIEs');
  });

  it('shows only the BIEs that have one of the chosen business contexts, and counts them in the title', () => {
    const retail = ctx(1, 'Retail');
    const eu = ctx(2, 'EU');
    const dialog = create([withContexts(1, retail, eu), withContexts(2, retail), withContexts(3, eu)]);
    dialog.ngOnInit();

    dialog.selectedContexts.set([eu]);
    expect(dialog.shownUsages().map(u => u.topLevelAsbiepId)).toEqual([1, 3]);
    expect(dialog.title).toBe('Where Used: 2 BIEs');

    dialog.selectedContexts.set([eu, retail]);
    expect(dialog.shownUsages().length).toBe(3);

    dialog.selectedContexts.set([]);
    expect(dialog.shownUsages().length).toBe(3);
  });

  it('passes the ids of the chosen business contexts, for the badges to be highlighted', () => {
    const retail = ctx(1, 'Retail');
    const eu = ctx(2, 'EU');
    const dialog = create([withContexts(1, retail, eu)]);
    dialog.ngOnInit();
    expect(dialog.selectedContextIds()).toEqual([]);
    dialog.selectedContexts.set([eu, retail]);
    expect(dialog.selectedContextIds()).toEqual([2, 1]);
  });

  it('draws the search bar with the branch selector on the left and the business context selector in advanced search, above the BIEs', () => {
    const html = readFileSync(join(process.cwd(), DIR + '.html'), 'utf8');
    expect(html).toMatch(/<score-search-bar[\s\S]*\(searchTriggered\)="onSearch\(\)"[\s\S]*<div branchSelector[\s\S]*<score-branch-selector multiple[\s\S]*<mat-divider[\s\S]*<div advancedSearchContent[\s\S]*<score-business-context-selector[\s\S]*<\/score-search-bar>/);
    expect(html).toContain('@for (usage of shownUsages()');
    expect(html).toContain('[highlightedContexts]="selectedContextIds()"');
  });

  // ----- the search input -----

  const withNodes = (id: number, propertyTerm: string,
                     nodes: { name: string; displayName?: string }[],
                     releaseId = 1, releaseNum = '10.12', displayName?: string, ...contexts: ReturnType<typeof ctx>[]) => ({
    ...withContexts(id, ...contexts),
    propertyTerm,
    displayName,
    releaseId,
    releaseNum,
    nodes: nodes.map((n, i) => ({
      bieType: 'BBIE', bieId: id * 10 + i, path: 'p' + i, hashPath: 'h' + i,
      name: n.name, displayName: n.displayName, assignments: []
    }))
  });

  it('filters the BIEs by the root or assigned node name/displayName only when search is triggered, updates the title, and combines with branch and business context', () => {
    const retail = ctx(1, 'Retail');
    const eu = ctx(2, 'EU');
    const dialog = create([
      withNodes(1, 'Party', [{ name: 'Government Issued Party Identifier', displayName: 'National ID' }], 1, '10.12', 'My Party', retail),
      withNodes(2, 'Party', [{ name: 'Tax Identifier' }], 1, '10.12', undefined, eu),
      withNodes(3, 'Invoice', [{ name: 'Government Agency Code' }], 2, '10.13.3', undefined, retail),
    ]);
    dialog.ngOnInit();

    // Typing alone does not filter or change the applied search text until Enter or Search is triggered.
    dialog.searchText.set('my');
    expect(dialog.appliedSearchText()).toBe('');
    expect(dialog.shownUsages().length).toBe(3);
    expect(dialog.title).toBe('Where Used: 3 BIEs');

    // Triggering search matches root displayName ('My Party').
    dialog.onSearch();
    expect(dialog.appliedSearchText()).toBe('my');
    expect(dialog.shownUsages().map(u => u.topLevelAsbiepId)).toEqual([1]);
    expect(dialog.title).toBe('Where Used: 1 BIE');

    // Searching by root propertyTerm ('party') matches both BIEs whose root is 'Party'.
    dialog.searchText.set('party');
    dialog.onSearch();
    expect(dialog.shownUsages().map(u => u.topLevelAsbiepId)).toEqual([1, 2]);
    expect(dialog.title).toBe('Where Used: 2 BIEs');

    // Searching by assigned node displayName or name matches the BIEs containing those nodes once triggered.
    dialog.searchText.set('national');
    dialog.onSearch();
    expect(dialog.shownUsages().map(u => u.topLevelAsbiepId)).toEqual([1]);

    dialog.searchText.set('government');
    dialog.onSearch();
    expect(dialog.shownUsages().map(u => u.topLevelAsbiepId)).toEqual([1, 3]);
    expect(dialog.title).toBe('Where Used: 2 BIEs');

    dialog.selectedReleases.set(dialog.releases().filter(r => r.releaseId === 1));
    expect(dialog.shownUsages().map(u => u.topLevelAsbiepId)).toEqual([1]);
    expect(dialog.title).toBe('Where Used: 1 BIE');

    dialog.selectedContexts.set([eu]);
    expect(dialog.shownUsages()).toEqual([]);
    expect(dialog.title).toBe('Nothing found');

    dialog.selectedReleases.set([]);
    dialog.selectedContexts.set([]);
    dialog.searchText.set('   ');
    expect(dialog.shownUsages().map(u => u.topLevelAsbiepId)).toEqual([1, 3]);
    dialog.onSearch();
    expect(dialog.shownUsages().length).toBe(3);
  });

  it('opens advanced search by default only when business contexts are pre-selected', () => {
    const retail = ctx(1, 'Retail');
    const withoutPreselected = create([withContexts(1, retail)]);
    withoutPreselected.ngOnInit();
    expect(withoutPreselected.initialAdvancedSearch()).toBe(false);
    TestBed.resetTestingModule();

    const withPreselected = create([withContexts(1, retail)], { businessContextIds: [1] });
    withPreselected.ngOnInit();
    expect(withPreselected.initialAdvancedSearch()).toBe(true);
  });

  // ----- the branch selector -----

  const inRelease = (id: number, releaseId: number, releaseNum: string, ...contexts: ReturnType<typeof ctx>[]) =>
    ({ ...withContexts(id, ...contexts), releaseId, releaseNum });

  it('offers the branches of the BIEs once each, the newest first, and keeps every BIE until one is chosen', () => {
    const dialog = create([inRelease(1, 1, '10.9'), inRelease(2, 2, '10.13.3'), inRelease(3, 2, '10.13.3'), inRelease(4, 3, '10.12')]);
    dialog.ngOnInit();

    expect(dialog.releases().map(r => r.releaseNum)).toEqual(['10.13.3', '10.12', '10.9']);
    expect(dialog.selectedReleases()).toEqual([]);
    expect(dialog.shownUsages().length).toBe(4);
  });

  it('shows the BIEs of the chosen branches that have the chosen business contexts: both choices narrow it', () => {
    const retail = ctx(1, 'Retail');
    const eu = ctx(2, 'EU');
    const dialog = create([
      inRelease(1, 1, '10.12', retail), inRelease(2, 1, '10.12', eu), inRelease(3, 2, '10.13.3', retail), inRelease(4, 2, '10.13.3', eu)]);
    dialog.ngOnInit();

    dialog.selectedReleases.set(dialog.releases().filter(r => r.releaseId === 2));
    expect(dialog.shownUsages().map(u => u.topLevelAsbiepId)).toEqual([3, 4]);

    dialog.selectedContexts.set([retail]);
    expect(dialog.shownUsages().map(u => u.topLevelAsbiepId)).toEqual([3]);
    expect(dialog.title).toBe('Where Used: 1 BIE');
  });

  it('starts with the branches and business contexts chosen in the search it was opened from, leaving out those no BIE has', () => {
    const retail = ctx(1, 'Retail');
    const dialog = create([
      inRelease(1, 1, '10.12', retail), inRelease(2, 2, '10.13.3', ctx(2, 'EU'))], { releaseIds: [2, 99], businessContextIds: [2, 77] });
    dialog.ngOnInit();

    expect(dialog.selectedReleases().map(r => r.releaseId)).toEqual([2]);
    expect(dialog.selectedContexts().map(c => c.businessContextId)).toEqual([2]);
    expect(dialog.shownUsages().map(u => u.topLevelAsbiepId)).toEqual([2]);
  });

  // ----- the BIEs of the list -----

  it('asks for the BIEs of the term of the row, and says it is loading until they arrive', () => {
    const later = new Subject<BusinessTermUsage[]>();
    const dialog = create(later);
    dialog.ngOnInit();

    expect(getUsages).toHaveBeenCalledWith(5);
    expect(dialog.loading()).toBe(true);
    expect(dialog.title).toBe('Where Used');

    later.next([usage(1, '2026-01-01T00:00:00')]);
    later.complete();
    expect(dialog.loading()).toBe(false);
  });

  it('shows the number of BIEs in the title, in the singular for one', () => {
    const one = create([usage(1, '2026-01-01T00:00:00')]);
    one.ngOnInit();
    expect(one.title).toBe('Where Used: 1 BIE');
    TestBed.resetTestingModule();

    const three = create([1, 2, 3].map(i => usage(i, '2026-01-0' + i + 'T00:00:00')));
    three.ngOnInit();
    expect(three.title).toBe('Where Used: 3 BIEs');
    expect(three.usages().length).toBe(3);
  });

  it('says nothing was found when the term is assigned to no BIE', () => {
    const dialog = create([]);
    dialog.ngOnInit();

    expect(dialog.usages()).toEqual([]);
    expect(dialog.title).toBe('Nothing found');
  });

  it('keeps the order of the server, the most recently updated first', () => {
    const dialog = create([usage(30, '2026-03-05T13:45:00'), usage(20, '2026-02-01T08:30:00'), usage(10, '2026-01-10T09:00:00')]);
    dialog.ngOnInit();

    expect(dialog.usages().map(u => u.topLevelAsbiepId)).toEqual([30, 20, 10]);
  });

  it('keeps the owner, the state and the time of the last update of each BIE for the row', () => {
    const dialog = create([usage(30, '2026-03-05T13:45:00', 'Production'), usage(10, '2026-01-10T09:00:00', 'QA')]);
    dialog.ngOnInit();

    const [first, second] = dialog.usages();
    expect(first.state).toBe('Production');
    expect(first.owner.loginId).toBe('owner');
    expect(first.lastUpdated.who.loginId).toBe('updater');
    expect(first.lastUpdated.when.toISOString()).toBe(new Date('2026-03-05T13:45:00').toISOString());
    expect(second.state).toBe('QA');
  });

  describe('page', () => {
    const html = readFileSync(join(process.cwd(), DIR + '.html'), 'utf8');
    const css = readFileSync(join(process.cwd(), DIR + '.css'), 'utf8');

    it('draws each BIE with the tree of a usage, named after the term', () => {
      expect(html).toMatch(/<score-business-term-usage-tree \[usage\]="usage" \[businessTerm\]="data\.businessTerm"\s+\[highlightedContexts\]="selectedContextIds\(\)"\s+\[searchText\]="appliedSearchText\(\)"\/>/);
    });

    it('scrolls the body of the dialog only: the title stays and the dialog does not scroll as a whole', () => {
      expect(css).toMatch(/score-dialog-page\.bt-usage-dialog\s*\{[^}]*display:\s*flex[^}]*flex-direction:\s*column[^}]*max-height:\s*90vh/);
      expect(css).toMatch(/\.dialog-body\.mat-mdc-dialog-content\s*\{[^}]*min-height:\s*0[^}]*overflow-y:\s*auto/);
      // The trees are as high as their rows (up to a cap): nothing in the page scrolls on its own other than the body.
      const overflow = css.match(/overflow(-y)?:\s*(auto|scroll)/g) ?? [];
      expect(overflow.length).toBe(1);
    });
  });
});
