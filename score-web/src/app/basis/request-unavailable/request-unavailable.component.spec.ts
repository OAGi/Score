import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap } from '@angular/router';
import { of } from 'rxjs';
import { RequestUnavailableComponent } from './request-unavailable.component';
import { WebPageInfoService } from '../basis.service';

describe('RequestUnavailableComponent', () => {
  function render(query: Record<string, string>): HTMLElement {
    TestBed.configureTestingModule({
      imports: [RequestUnavailableComponent],
      providers: [
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap(query) } } },
        { provide: WebPageInfoService, useValue: { load: () => of(undefined) } },
      ]
    });
    const fixture = TestBed.createComponent(RequestUnavailableComponent);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  it('is drawn in the frame of the sign-in page, and tells a refused user that the request was not sent to them', () => {
    const page = render({ reason: 'denied' });

    expect(page.querySelector('.auth-shell')).not.toBeNull();
    expect(page.querySelector('[data-id="title"]')?.textContent).toBe('Access denied');
    expect(page.querySelector('[data-id="text"]')?.textContent).toContain('sent to another user');
    expect(page.querySelector('a.auth-form-button')?.getAttribute('href')).toBe('/');
  });

  it('tells an owner that the request was already answered', () => {
    const page = render({ reason: 'answered' });

    expect(page.querySelector('[data-id="title"]')?.textContent).toBe('Already answered');
    expect(page.querySelector('[data-id="text"]')?.textContent).toContain('already accepted');
  });

  it('tells an owner that the owner of the item has changed', () => {
    const page = render({ reason: 'changed' });

    expect(page.querySelector('[data-id="title"]')?.textContent).toBe('Owner changed');
    expect(page.querySelector('[data-id="text"]')?.textContent).toContain('ownership of the requested item has changed');
  });

  it('shows the text of a request that is not valid or has expired for every other reason, whatever the address says', () => {
    for (const reason of ['invalid', '', 'anything', '<script>alert(1)</script>', 'DENIED', 'Answered']) {
      TestBed.resetTestingModule();
      const page = render({ reason });

      expect(page.querySelector('[data-id="title"]')?.textContent).toBe('Request not available');
      expect(page.querySelector('[data-id="text"]')?.textContent).toContain('not valid or has expired');
      expect(page.innerHTML).not.toContain('<script>');
    }
    TestBed.resetTestingModule();
    expect(render({}).querySelector('[data-id="title"]')?.textContent).toBe('Request not available');
  });
});
