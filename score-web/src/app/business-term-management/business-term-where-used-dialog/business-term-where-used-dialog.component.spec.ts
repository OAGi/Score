import {readFileSync} from 'node:fs';
import {join} from 'node:path';
import {TestBed} from '@angular/core/testing';
import {MAT_DIALOG_DATA} from '@angular/material/dialog';
import {of, Subject} from 'rxjs';
import {BusinessTermUsage} from '../domain/business-term';
import {BusinessTermService} from '../domain/business-term.service';
import {BusinessTermWhereUsedDialogComponent} from './business-term-where-used-dialog.component';

const DIR = 'src/app/business-term-management/business-term-where-used-dialog/business-term-where-used-dialog.component';

function usage(id: number, when: string, state = 'WIP'): BusinessTermUsage {
  return {
    topLevelAsbiepId: id, propertyTerm: 'Purchase Order', version: '1.0', state, releaseId: 12, releaseNum: '10.12',
    owner: {userId: 1, loginId: 'owner', username: 'Owner'} as any,
    lastUpdated: {who: {userId: 2, loginId: 'updater', username: 'Updater'} as any, when: new Date(when)},
    nodes: []
  };
}

describe('BusinessTermWhereUsedDialogComponent', () => {
  let getUsages: ReturnType<typeof vi.fn>;

  function create(usages: BusinessTermUsage[] | Subject<BusinessTermUsage[]> = [], chosen: object = {}): BusinessTermWhereUsedDialogComponent {
    getUsages = vi.fn(() => Array.isArray(usages) ? of(usages) : usages);
    TestBed.configureTestingModule({
      providers: [
        {provide: BusinessTermService, useValue: {getBusinessTermUsages: getUsages}},
        {provide: MAT_DIALOG_DATA, useValue: {businessTermId: 5, businessTerm: 'Order Number', ...chosen}},
      ]
    });
    return TestBed.runInInjectionContext(() => new BusinessTermWhereUsedDialogComponent());
  }

  afterEach(() => TestBed.resetTestingModule());

  // ----- the business context selector -----

  const ctx = (id: number, name: string) => ({businessContextId: id, guid: 'g' + id, name});
  const withContexts = (id: number, ...contexts: ReturnType<typeof ctx>[]) => ({...usage(id, '2026-01-0' + id + 'T00:00:00'), businessContexts: contexts});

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

  it('draws the selector above the BIEs, and the BIEs that are left', () => {
    const html = readFileSync(join(process.cwd(), DIR + '.html'), 'utf8');
    expect(html).toMatch(/<mat-card class="bt-usage-filter">\s*<score-branch-selector multiple[\s\S]*bt-usage-filter-divider[\s\S]*<score-business-context-selector/);
    expect(html).toContain('@for (usage of shownUsages()');
    expect(html).toContain('[highlightedContexts]="selectedContextIds()"');
  });

  // ----- the branch selector -----

  const inRelease = (id: number, releaseId: number, releaseNum: string, ...contexts: ReturnType<typeof ctx>[]) =>
    ({...withContexts(id, ...contexts), releaseId, releaseNum});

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

  it('counts the BIEs of each branch for the branch choices', () => {
    const dialog = create([inRelease(1, 1, '10.12'), inRelease(2, 2, '10.13.3'), inRelease(3, 2, '10.13.3')]);
    dialog.ngOnInit();

    expect(dialog.releases().map(r => [r.releaseNum, r.count])).toEqual([['10.13.3', 2], ['10.12', 1]]);
  });

  it('starts with the branches and business contexts chosen in the search it was opened from, leaving out those no BIE has', () => {
    const retail = ctx(1, 'Retail');
    const dialog = create([
      inRelease(1, 1, '10.12', retail), inRelease(2, 2, '10.13.3', ctx(2, 'EU'))], {releaseIds: [2, 99], businessContextIds: [2, 77]});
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
      expect(html).toMatch(/<score-business-term-usage-tree \[usage\]="usage" \[businessTerm\]="data\.businessTerm"\s+\[highlightedContexts\]="selectedContextIds\(\)"\/>/);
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
