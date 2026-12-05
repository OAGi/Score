import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Observable, of, Subject, throwError } from 'rxjs';
import { GithubIssuesComponent } from './github-issues.component';
import { GithubIntegrationService, LibraryMilestone } from '../../../cc-management/domain/github-integration.service';

describe('GitHub Issues on the Home page', () => {
  let fixture: ComponentFixture<GithubIssuesComponent>;
  const spinner = () => (fixture.nativeElement as HTMLElement).querySelector('.github-issues-spinner mat-spinner');
  const render = (enabled: boolean, entries: Observable<LibraryMilestone[]> = of([])) => {
    TestBed.configureTestingModule({
      imports: [GithubIssuesComponent],
      providers: [{
        provide: GithubIntegrationService,
        useValue: { getStatus: () => of({ enabled, connected: false }), getLibraryMilestones: () => entries }
      }]
    });
    fixture = TestBed.createComponent(GithubIssuesComponent);
    fixture.componentRef.setInput('libraryId', 1);
    fixture.detectChanges();
    return (fixture.nativeElement as HTMLElement).textContent.replace(/\s+/g, ' ').trim();
  };

  it('is not there while the integration is off', () => {
    expect(render(false)).toBe('');
  });

  it('spins while the issues are read, and no longer', () => {
    const answer = new Subject<LibraryMilestone[]>();
    render(true, answer);
    expect(spinner()).toBeTruthy();
    answer.next([]);
    // The tests run without zone.js, which in the application has the view checked after an answer.
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
    expect(spinner()).toBeNull();
  });

  it('says that there are no linked issues', () => {
    expect(render(true)).toMatch(/^GitHub Issues ?No linked issues$/);
  });

  it('does not say that there are none when they could not be read', () => {
    expect(render(true, throwError(() => new Error()))).toMatch(/^GitHub Issues ?Could not load the linked issues\.$/);
  });
});
