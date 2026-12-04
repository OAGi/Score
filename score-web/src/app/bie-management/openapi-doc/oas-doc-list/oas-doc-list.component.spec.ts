import { OasDocListComponent } from './oas-doc-list.component';
import { readFileSync } from 'node:fs';

const template = readFileSync('src/app/bie-management/openapi-doc/oas-doc-list/oas-doc-list.component.html', 'utf8');

describe('OasDocListComponent', () => {
  it('should be defined', () => {
    expect(OasDocListComponent).toBeTruthy();
  });

  /** #756: the OpenAPI Version is a number such as 3.1, so a link to it opened the Not Found page. */
  it('shows the OpenAPI Version as plain text, not as a link', () => {
    const column = template.match(/scoreColumnDef="openAPIVersion"[\s\S]*?<\/ng-container>/)?.[0] ?? '';
    expect(column).toContain('displayOpenApiVersion(element.openAPIVersion)');
    expect(column).not.toContain('<a ');
    expect(column).not.toContain('href');
  });
});
