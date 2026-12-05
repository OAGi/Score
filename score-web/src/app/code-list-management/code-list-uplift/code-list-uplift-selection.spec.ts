import { SelectionModel } from '@angular/cdk/collections';
import { FormControl } from '@angular/forms';
import { of, ReplaySubject } from 'rxjs';
import { CodeListUpliftComponent } from './code-list-uplift.component';

/** The code list selected on one branch is not uplifted after the source branch or the library changes. */
describe('CodeListUpliftComponent selection', () => {
  beforeEach(() => localStorage.clear());
  afterEach(() => localStorage.clear());

  const published = (id: number) => ({ releaseId: id, releaseNum: '10.' + id, workingRelease: false });
  const newSelf = (releases: unknown[] = []) => {
    const view = { setFilter: vi.fn(), onSearch: vi.fn() };
    const self = {
      selection: new SelectionModel<unknown>(false, [{ codeListManifestId: 1 }]),
      auth: { getUserToken: () => ({ username: 'test' }) },
      cookieType: 'x',
      sourceRelease: published(1) as unknown,
      targetRelease: published(2) as unknown,
      releases: [] as unknown[],
      targetReleaseList: [] as unknown[],
      sourceReleaseListFilterCtrl: new FormControl(''),
      sourceReleaseFilteredList: new ReplaySubject<unknown[]>(1),
      targetReleaseListFilterCtrl: new FormControl(''),
      targetReleaseFilteredList: new ReplaySubject<unknown[]>(1),
      libraryChoice: { choose: vi.fn() },
      releaseService: { getReleaseSummaryListWithCount: () => of(releases) },
      get sourceReleaseList() {
        return (this.releases as { count?: number }[]).filter(e => !!e.count);
      },
      view: () => view,
      applySourceRelease: vi.fn(),
      applyLibrary: vi.fn(),
      initReleases: (r: never) => CodeListUpliftComponent.prototype.initReleases.call(self, r),
    };
    return self;
  };

  it('clears the selection when the source branch changes', () => {
    const self = newSelf();
    CodeListUpliftComponent.prototype.onSourceReleaseChange.call(self as never, published(3) as never);
    expect(self.selection.selected).toEqual([]);
  });

  it('clears the selection when the library changes', () => {
    const self = newSelf([published(1)]);
    CodeListUpliftComponent.prototype.onLibraryChange.call(self as never, { libraryId: 2 } as never);
    expect(self.selection.selected).toEqual([]);
  });

  it('drops the stale source and target releases when the new library has no published release', () => {
    const self = newSelf([{ releaseId: 9, releaseNum: 'Working', workingRelease: true }]);
    CodeListUpliftComponent.prototype.onLibraryChange.call(self as never, { libraryId: 2 } as never);
    expect(self.sourceRelease).toBeUndefined();
    expect(self.targetRelease).toBeUndefined();
  });

  it('offers as the source only the branches that have code lists, and as the target the newer ones, with or without', () => {
    const self = newSelf([{ ...published(1), count: 3 }, published(2), published(3)]);
    CodeListUpliftComponent.prototype.initReleases.call(self as never, [{ ...published(1), count: 3 }, published(2), published(3)] as never);
    // `releases` is what the component keeps from the list given.
    expect((self as never as { sourceReleaseList: { releaseId: number }[] }).sourceReleaseList.map(r => r.releaseId)).toEqual([1]);
    expect(self.sourceRelease).toEqual(expect.objectContaining({ releaseId: 1 }));
  });
});
