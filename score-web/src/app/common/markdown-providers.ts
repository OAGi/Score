import { HttpClient } from '@angular/common/http';
import { MARKED_OPTIONS, provideMarkdown } from 'ngx-markdown';

/**
 * What a component needs to show Markdown with the {@code <markdown>} element. The few screens that show it list this in
 * their own providers, so that the Markdown library comes with those screens, not with the first page of the application.
 */
export const MARKDOWN_PROVIDERS = provideMarkdown({
  loader: HttpClient,
  markedOptions: {
    provide: MARKED_OPTIONS,
    useValue: {
      gfm: true,
      breaks: false,
      pedantic: false,
    }
  }
});
