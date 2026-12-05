import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { BusinessTermService } from './business-term.service';

describe('BusinessTermService.update', () => {
  it('sends back the definition that was loaded, so that it is not erased', () => {
    TestBed.configureTestingModule({ providers: [BusinessTermService, provideHttpClient(), provideHttpClientTesting()] });

    TestBed.inject(BusinessTermService).update({ businessTermId: 3, businessTerm: 'Term', definition: 'Kept', comment: 'new' } as any)
      .subscribe();

    const request = TestBed.inject(HttpTestingController).expectOne('/api/business-terms/3');
    expect(request.request.body.definition).toBe('Kept');
  });
});
