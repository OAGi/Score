import {TestBed} from '@angular/core/testing';
import {Component} from '@angular/core';
import {provideRouter, Router, Routes} from '@angular/router';
import {firstSegmentMatcher} from './routes';

@Component({template: '', standalone: true}) class StubComponent {}
@Component({template: '', standalone: true}) class NotFoundStub {}

describe('firstSegmentMatcher', () => {
  const loaded: string[] = [];

  // The lazy feature declares its own full paths, like the real feature modules do, including nested prefixes.
  const featureRoutes: Routes = [
    {path: 'profile_bie', component: StubComponent},
    {path: 'profile_bie/express', component: StubComponent},
    {path: 'profile_bie/express/oas_doc', component: StubComponent},
    {path: 'bie_package/:id', component: StubComponent},
  ];

  const routes: Routes = [
    {
      matcher: firstSegmentMatcher('profile_bie', 'bie_package'),
      loadChildren: () => {
        loaded.push('bie');
        return Promise.resolve(featureRoutes);
      }
    },
    {path: '**', component: NotFoundStub}
  ];

  beforeEach(() => {
    loaded.length = 0;
    TestBed.configureTestingModule({providers: [provideRouter(routes)]});
  });

  async function urlFor(path: string): Promise<string> {
    const router = TestBed.inject(Router);
    await router.navigateByUrl(path);
    let leaf = router.routerState.snapshot.root;
    while (leaf.firstChild) {
      leaf = leaf.firstChild;
    }
    return leaf.routeConfig?.path ?? '';
  }

  it('loads the feature on its first segment and resolves nested prefixes', async () => {
    expect(await urlFor('/profile_bie')).toBe('profile_bie');
    expect(await urlFor('/profile_bie/express')).toBe('profile_bie/express');
    expect(await urlFor('/profile_bie/express/oas_doc')).toBe('profile_bie/express/oas_doc');
    expect(await urlFor('/bie_package/7')).toBe('bie_package/:id');
    expect(loaded).toEqual(['bie']);
  });

  it('does not load the feature for other URLs', async () => {
    expect(await urlFor('/core_component')).toBe('**');
    expect(loaded).toEqual([]);
  });

  it('falls through to the wildcard when the feature has no matching child', async () => {
    expect(await urlFor('/profile_bie/unknown')).toBe('**');
  });
});
