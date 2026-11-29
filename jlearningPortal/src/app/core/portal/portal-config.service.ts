import { HttpClient } from '@angular/common/http';
import { Service, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

export const DEFAULT_PORTAL_NAME = 'jLearning';

interface PortalConfig {
  readonly name?: string;
}

/**
 * The portal's brand name, set by the server's `PORTAL_NAME` setting. Loaded once at startup;
 * if the server can't be reached it stays at the default so the app still renders.
 */
@Service()
export class PortalConfigService {
  private readonly http = inject(HttpClient);
  private readonly _name = signal(DEFAULT_PORTAL_NAME);

  readonly name = this._name.asReadonly();

  async load(): Promise<void> {
    try {
      const config = await firstValueFrom(this.http.get<PortalConfig>('/api/v1/portal-config'));
      const name = config?.name?.trim();
      if (name) {
        this._name.set(name);
      }
    } catch {
      // Keep the default name.
    }
  }
}
