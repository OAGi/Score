import { CodeListUpliftComponent } from './code-list-uplift.component';

describe('CodeListUpliftComponent', () => {
  it('should be defined', () => {
    expect(CodeListUpliftComponent).toBeTruthy();
  });
});

/** #752: the Target Branch of the previous library must not stay when the new library has no newer release. */
describe('CodeListUpliftComponent.initReleases', () => {
  function release(releaseId: number, count = 0): any {
    return { releaseId, releaseNum: '' + releaseId, workingRelease: false, count };
  }

  /** The component without its constructor: only what initReleases reads. */
  function component(previousTarget: any): any {
    const self: any = Object.create(CodeListUpliftComponent.prototype);
    self.auth = { getUserToken: () => ({ userId: 'u', roles: [] }) };
    self.selection = { clear: () => {} };
    self.view = () => ({ setFilter: () => {} });
    self.sourceReleaseListFilterCtrl = { valueChanges: { subscribe: () => {} }, setValue: () => {} };
    self.targetReleaseListFilterCtrl = { valueChanges: { subscribe: () => {} }, setValue: () => {} };
    self.sourceReleaseFilteredList = { next: () => {} };
    self.targetReleaseFilteredList = { next: () => {} };
    self.targetRelease = previousTarget;
    return self;
  }

  it('clears the Target Branch when the new library has no newer release', () => {
    const self = component(release(99));
    self.initReleases([release(1, 3)]);
    expect(self.sourceRelease.releaseId).toBe(1);
    expect(self.targetRelease).toBeUndefined();
  });

  it('chooses the first newer release as the Target Branch', () => {
    const self = component(release(99));
    self.initReleases([release(1, 3), release(2), release(3)]);
    expect(self.sourceRelease.releaseId).toBe(1);
    expect(self.targetRelease.releaseId).toBe(2);
  });
});
