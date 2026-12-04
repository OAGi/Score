import { Component, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import { AboutService } from './domain/about.service';
import { ProductInfo } from './domain/about';
import { projectVersion } from '../../../environments/version';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  selector: 'score-about',
  styleUrl: './about.component.css',
  templateUrl: './about.component.html'
})
export class AboutComponent implements OnInit {
  private service = inject(AboutService);


  productInfos: ProductInfo[] = [];

  constructor() {
    const webProductInfo = new ProductInfo();
    webProductInfo.productName = 'score-web';
    webProductInfo.productVersion = projectVersion;

    this.productInfos.push(webProductInfo);
  }

  ngOnInit() {
    this.service.getProductInfo().subscribe(resp => {
      this.productInfos.push(...resp);
    });
  }

}
