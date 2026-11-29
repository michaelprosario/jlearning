import { Service, inject } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { RouterStateSnapshot, TitleStrategy } from '@angular/router';
import { PortalConfigService } from './portal-config.service';

/** Browser title bar: "Page title · Brand", or just the brand when a page has no title. */
@Service()
export class PortalTitleStrategy extends TitleStrategy {
  private readonly title = inject(Title);
  private readonly portal = inject(PortalConfigService);

  override updateTitle(snapshot: RouterStateSnapshot): void {
    const page = this.buildTitle(snapshot);
    const brand = this.portal.name();
    this.title.setTitle(page ? `${page} · ${brand}` : brand);
  }
}
