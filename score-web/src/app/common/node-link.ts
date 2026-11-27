/**
 * Builds the link of a tree node of a detail page from the address of the page.
 *
 * Only the path of the address is searched for the ID of the component or the BIE. Searching the whole address
 * found the ID in the host name or in the port first (e.g. `42` in `localhost:4200`) and cut the link there.
 */
export function buildNodeLink(location: { origin: string, pathname: string }, id: string | number, queryPath: string): string {
  const segments = location.pathname.split('/');
  const idIdx = segments.lastIndexOf(id.toString());
  const pagePath = (idIdx < 0) ? location.pathname : segments.slice(0, idIdx + 1).join('/');
  return location.origin + pagePath + '/' + queryPath;
}
