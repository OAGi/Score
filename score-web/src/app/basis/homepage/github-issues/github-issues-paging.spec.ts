import { ElementRef } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Observable, of, Subject, throwError } from 'rxjs';
import { GithubIssuesComponent } from './github-issues.component';
import { GithubIntegrationService, LibraryIssuesRequest } from '../../../cc-management/domain/github-integration.service';

describe('GitHub Issues pages', () => {
  const milestones = [
    { title: '2', openCount: 25, closedCount: 3, myOpenCount: 12, myClosedCount: 0 },
    { title: '1', openCount: 1, closedCount: 0, myOpenCount: 0, myClosedCount: 0 }
  ];
  const page = (...numbers: number[]) =>
    of({ list: numbers.map(issueNumber => ({ issue: { issueNumber } })), length: 25 } as any);

  const component = (answer: (request: LibraryIssuesRequest) => Observable<any> = () => page(1)) => {
    const getLibraryIssues = vi.fn(answer);
    TestBed.configureTestingModule({providers: [
      {provide: GithubIntegrationService, useValue: {
        getStatus: () => of({ enabled: true, connected: false }),
        getLibraryMilestones: () => of(milestones), getLibraryIssues
      }},
      { provide: ElementRef, useValue: new ElementRef(document.createElement('div')) }]});
    const created = TestBed.runInInjectionContext(() => new GithubIssuesComponent());
    created.username = 'paging-spec';
    created.libraryId = 3;
    created.ngOnChanges();
    created.ngOnInit();
    return { c: created, getLibraryIssues, lastRequest: () => getLibraryIssues.mock.lastCall![0] };
  };
  const numbers = (c: GithubIssuesComponent) => c.rows.map(t => t.issue.issueNumber);

  afterEach(() => localStorage.clear());

  it('reads only the first page of the first milestone: the open issues, the latest link first', () => {
    const { getLibraryIssues, lastRequest } = component();
    expect(getLibraryIssues).toHaveBeenCalledTimes(1);
    expect(lastRequest()).toEqual({libraryId: 3, milestone: '2', state: 'open', mine: false,
      sortActive: 'linkedAt', sortDirection: 'desc', pageIndex: 0, pageSize: 10});
  });

  it('reads a page for the paginator, and the first one for another milestone, scope, sort or state', () => {
    const { c, lastRequest } = component();
    const turn = () => c.onPage({ pageIndex: 2, pageSize: 10, length: 25 });
    turn();
    expect(lastRequest().pageIndex).toBe(2);
    c.onScopeChange('mine');
    expect(lastRequest()).toMatchObject({ mine: true, pageIndex: 0 });
    expect(c.length).toBe(25);
    turn();
    c.onSortChange({ active: 'issue', direction: 'asc' });
    expect(lastRequest()).toMatchObject({ sortActive: 'issue', sortDirection: 'asc', pageIndex: 0 });
    turn();
    c.onScopeChange('all');
    c.onStateChange('closed');
    expect(lastRequest()).toMatchObject({ state: 'closed', pageIndex: 0 });
    turn();
    c.onMilestoneChange('1');
    c.onStateChange('open');
    expect(lastRequest()).toMatchObject({ milestone: '1', pageIndex: 0 });
  });

  it('counts the issues of the scope from the milestone, and reads nothing when there are none', () => {
    const { c, getLibraryIssues } = component();
    expect([c.countIn('open'), c.countIn('closed'), c.allCount, c.myCount]).toEqual([25, 3, 28, 12]);
    c.onScopeChange('mine');
    expect([c.countIn('open'), c.countIn('closed')]).toEqual([12, 0]);
    getLibraryIssues.mockClear();
    c.onStateChange('closed');
    expect(getLibraryIssues).not.toHaveBeenCalled();
    expect([c.rows.length, c.length, c.pageLoading]).toEqual([0, 0, false]);
  });

  it('keeps the page of the latest request when an earlier one answers later', () => {
    const answers: Subject<any>[] = [];
    const { c } = component(() => {
      const answer = new Subject<any>();
      answers.push(answer);
      return answer;
    });
    c.onPage({ pageIndex: 1, pageSize: 10, length: 25 });
    answers[1].next({ list: [{ issue: { issueNumber: 11 } }], length: 25 });
    answers[0].next({ list: [{ issue: { issueNumber: 1 } }], length: 25 });
    expect(numbers(c)).toEqual([11]);
    expect(c.pageLoading).toBe(false);
  });

  it('says that a page could not be read, and reads the next one that is asked for', () => {
    let fail = true;
    const { c } = component(() => fail ? throwError(() => new Error()) : page(11));
    expect([c.pageFailed, c.rows.length]).toEqual([true, 0]);
    fail = false;
    c.onPage({ pageIndex: 1, pageSize: 10, length: 25 });
    expect(c.pageFailed).toBe(false);
    expect(numbers(c)).toEqual([11]);
  });
});
