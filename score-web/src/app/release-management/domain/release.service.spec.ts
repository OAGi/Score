import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ReleaseService } from './release.service';

describe('ReleaseService branches with their numbers', () => {
  const releases = [{ releaseId: 3, releaseNum: '10.13.3' }, { releaseId: 2, releaseNum: '10.12' }, { releaseId: 1, releaseNum: '10.9' }];

  function load(options?: { filter?: Record<string, string>, dropEmpty?: boolean }) {
    TestBed.configureTestingModule({ providers: [ReleaseService, provideHttpClient(), provideHttpClientTesting()] });
    const http = TestBed.inject(HttpTestingController);
    const result: any[] = [];

    TestBed.inject(ReleaseService).getReleaseSummaryListWithCount('bies', 7, ['Published'], options)
      .subscribe(r => result.push(...r));
    http.expectOne(req => req.url === '/api/releases/summaries' && req.params.get('releaseStates') === 'Published').flush(releases);
    const counts = http.expectOne(req => req.url === '/api/bies/counts');
    counts.flush([{ releaseNum: '10.13.3', count: 2 }, { releaseNum: '10.9', count: 5 }]);
    http.verify();
    return { result, params: counts.request.params };
  }

  it('gives each branch the number of its release number, 0 where there is none, asking by the library alone', () => {
    const { result, params } = load();

    expect(result.map(r => [r.releaseNum, r.count])).toEqual([['10.13.3', 2], ['10.12', 0], ['10.9', 5]]);
    expect(params.keys()).toEqual(['libraryId']);
    expect(params.get('libraryId')).toBe('7');
  });

  it('asks for the numbers with what the list of the screen always applies, by the library asked for', () => {
    const { params } = load({ filter: { access: 'CanView', excludePropertyTerms: 'Meta Header', libraryId: '99' } });

    expect(params.get('access')).toBe('CanView');
    expect(params.get('excludePropertyTerms')).toBe('Meta Header');
    expect(params.get('libraryId')).toBe('7');
  });

  it('can leave out the branches that have none', () => {
    const { result } = load({ dropEmpty: true });

    expect(result.map(r => r.releaseNum)).toEqual(['10.13.3', '10.9']);
  });
});
