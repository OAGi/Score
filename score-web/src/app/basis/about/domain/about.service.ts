import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { ProductInfo, WebPageInfo } from './about';

@Injectable({ providedIn: 'root' })
export class AboutService {
  private http = inject(HttpClient);



  getProductInfo(): Observable<ProductInfo[]> {
    return this.http.get<ProductInfo[]>('api/info/products');
  }

  getWebPageInfo(): Observable<WebPageInfo> {
    return this.http.get<WebPageInfo>('api/info/webpages');
  }

  updateWebPageInfo(webPageInfo: WebPageInfo): Observable<any> {
    return this.http.post('/api/info/webpages', {
      brand: webPageInfo.brand,
      favicon: webPageInfo.favicon,
      signInStatement: webPageInfo.signInStatement,
      componentStateColorSetMap: webPageInfo.componentStateColorSetMap,
      releaseStateColorSetMap: webPageInfo.releaseStateColorSetMap
    });
  }

}
