import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { EMPTY } from 'rxjs';
import { MatTableDataSource } from '@angular/material/table';
import { HomepageComponent } from './homepage.component';

describe('HomepageComponent', () => {
  it('should be defined', () => {
    expect(HomepageComponent).toBeTruthy();
  });

  it('links a Data Type to the routed Data Type page, not to core_component/dt', () => {
    const link = (type: string) => HomepageComponent.prototype.ccLink.call({}, { type, manifestId: 5 } as any);
    expect(link('DT')).toBe('/data_type/5');
    expect(link('BDT')).toBe('/data_type/5');
    expect(link('ACC')).toBe('/core_component/acc/5');
  });

  it('does not disable the owner link of the Core Components by users table by the BIE branch', () => {
    const html = readFileSync(join(process.cwd(), 'src/app/basis/homepage/homepage.component.html'), 'utf8');
    const start = html.indexOf('<ng-container matColumnDef="username">');
    const end = html.indexOf('</ng-container>', start);
    const column = html.substring(start, end);
    expect(column).toContain('ccDestinationsOf(element.username)');
    expect(column).not.toContain('[class.disabled]');
  });

  it('opens the Core Component list of the users and states table on the Working release', () => {
    const html = readFileSync(join(process.cwd(), 'src/app/basis/homepage/homepage.component.html'), 'utf8');
    const start = html.indexOf('<ng-container matColumnDef="username">');
    const end = html.indexOf('<tr mat-header-row', start);
    const columns = html.substring(start, end);
    expect(columns.match(/ccDestinationsOf\(/g)?.length).toBe(5);
    expect(columns).not.toMatch(/q: q\(/);

    const self = { workingRelease: { releaseId: 7 }, q: HomepageComponent.prototype.q };
    const withRelease = HomepageComponent.prototype.ccQ.call(self, [{ key: 'states', value: 'WIP' }]);
    expect(atob(withRelease)).toBe('states=WIP&releaseId=7');
    self.workingRelease = undefined;
    expect(atob(HomepageComponent.prototype.ccQ.call(self, [{ key: 'states', value: 'WIP' }]))).toBe('states=WIP');
  });

  it.each(['numberOfCCsByUsersAndStates', 'numberOfBiesByUsersAndStates', 'numberOfCcExtsByUsersAndStates'])(
    'connects every new paginator and sort of %s, also after its section was away', name => {
      const component = Object.create(HomepageComponent.prototype) as any;
      component[name] = new MatTableDataSource<any>();
      const paginator = () => ({ page: EMPTY, initialized: EMPTY });
      const sort = () => ({ sortChange: EMPTY, initialized: EMPTY });
      component[name + 'Paginator'] = paginator();
      component[name + 'Sort'] = sort();

      // The section is destroyed, then created again.
      component[name + 'Paginator'] = undefined;
      component[name + 'Sort'] = undefined;
      const newPaginator = paginator();
      const newSort = sort();
      component[name + 'Paginator'] = newPaginator;
      component[name + 'Sort'] = newSort;

      expect(component[name].paginator).toBe(newPaginator);
      expect(component[name].sort).toBe(newSort);
    });

  it('filters the Core Components by users table by several users', () => {
    const self: any = {
      numberOfCCsByUsersAndStates: new MatTableDataSource<any>(),
      numberOfBiesByUsersAndStates: new MatTableDataSource<any>(),
      numberOfCcExtsByUsersAndStates: new MatTableDataSource<any>(),
    };
    HomepageComponent.prototype.ngAfterViewInit.call(self);
    const predicate = self.numberOfCCsByUsersAndStates.filterPredicate;
    expect(predicate({ username: 'a' }, 'a,b')).toBe(true);
    expect(predicate({ username: 'b' }, 'a,b')).toBe(true);
    expect(predicate({ username: 'c' }, 'a,b')).toBe(false);
  });

  it('takes the users that the new rows do not have out of the user filter', () => {
    const component = Object.create(HomepageComponent.prototype) as any;
    const table = new MatTableDataSource<any>();
    table.filter = 'a,b';

    expect(component.keepListedUsers(table, ['a', 'b'], ['b', 'c'])).toEqual(['b']);
    expect(table.filter).toBe('b');

    expect(component.keepListedUsers(table, ['b'], ['c'])).toEqual([]);
    expect(table.filter).toBe('');
  });

  it('lists the Core Components, Code Lists and Agency ID Lists the user worked on together, the latest first', () => {
    const cc = (n: number) => ({ type: 'ACC', den: 'cc' + n, manifestId: n, state: 'WIP', namespaceId: 1, lastUpdated: { when: new Date(2026, 0, n) } });
    const listEntry = (name: string, day: number, namespaceId = 1) => ({
      type: 'Code List',
      link: '/x/' + name,
      element: { name, state: 'WIP', namespaceId, lastUpdated: { when: new Date(2026, 0, day) } }
    });
    const self: any = {
      myRecentCCEntries: [cc(1), cc(3), cc(5)],
      myRecentListEntries: [listEntry('codeList', 4), listEntry('agencyIdList', 2), listEntry('old', 0)],
      namespaceUris: new Map([[1, 'http://ns']]),
      ccLink: HomepageComponent.prototype.ccLink,
      listCard: HomepageComponent.prototype['listCard'],
      capWork: HomepageComponent.prototype['capWork'],
      myWorkHasMore: { cc: false, bie: false, ext: false },
    };
    HomepageComponent.prototype['rebuildCcCards'].call(self);
    expect(self.myCcCards.map((c: any) => c.title)).toEqual(['cc5', 'codeList', 'cc3', 'agencyIdList', 'cc1', 'old']);
    self.myRecentCCEntries = [{ ...cc(1), type: 'DT', dtType: 'BDT' }];
    self.myRecentListEntries = [];
    HomepageComponent.prototype['rebuildCcCards'].call(self);
    expect(self.myCcCards[0].type).toBe('Data Type');
    self.myRecentCCEntries = [cc(5)];
    HomepageComponent.prototype['rebuildCcCards'].call(self);
    expect(self.myCcCards[0].details).toEqual([
      { label: 'Namespace', value: 'http://ns', placeholder: 'No namespace' },
      { label: 'Definition', value: undefined, placeholder: 'No definition' }]);
  });

  it('resolves Code List and Agency ID List namespaces when namespace summaries arrive after the lists', () => {
    const self: any = {
      myRecentCCEntries: [],
      myRecentListEntries: [
        {
          type: 'Code List',
          link: '/code_list/10',
          element: { name: 'Currency', state: 'WIP', namespaceId: 42, lastUpdated: { when: new Date(2026, 0, 5) } }
        }
      ],
      namespaceUris: new Map(),
      ccLink: HomepageComponent.prototype.ccLink,
      listCard: HomepageComponent.prototype['listCard'],
      capWork: HomepageComponent.prototype['capWork'],
      myWorkHasMore: { cc: false, bie: false, ext: false },
    };
    HomepageComponent.prototype['rebuildCcCards'].call(self);
    expect(self.myCcCards[0].details[0].value).toBeUndefined();

    self.namespaceUris = new Map([[42, 'http://example.org/ns']]);
    HomepageComponent.prototype['rebuildCcCards'].call(self);
    expect(self.myCcCards[0].details[0].value).toBe('http://example.org/ns');
  });

  it('shows 100 of the work at most, and tells with a plus that there is more only when there is', () => {
    const cards = (n: number) => Array.from({ length: n }, (_, i) => ({ title: 'c' + i }) as any);
    const self: any = { myWorkHasMore: { cc: false, bie: false, ext: false } };
    const capWork = HomepageComponent.prototype['capWork'];
    const workCount = HomepageComponent.prototype.workCount;

    let shown = capWork.call(self, cards(100), 'cc');
    expect(shown.length).toBe(100);
    expect(workCount.call(self, shown, 'cc')).toBe('100');

    shown = capWork.call(self, cards(101), 'cc');
    expect(shown.length).toBe(100);
    expect(workCount.call(self, shown, 'cc')).toBe('100+');

    shown = capWork.call(self, cards(3), 'bie');
    expect(workCount.call(self, shown, 'bie')).toBe('3');
    expect(self.myWorkHasMore).toEqual({ cc: true, bie: false, ext: false });
  });
});
