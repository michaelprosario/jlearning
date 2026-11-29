import { provideHttpClient, withFetch, withInterceptors } from '@angular/common/http';
import {
  ApplicationConfig,
  inject,
  provideAppInitializer,
  provideBrowserGlobalErrorListeners,
} from '@angular/core';
import { TitleStrategy, provideRouter, withComponentInputBinding } from '@angular/router';
import { routes } from './app.routes';
import { authInterceptor } from './core/auth/auth.interceptor';
import { PortalConfigService } from './core/portal/portal-config.service';
import { PortalTitleStrategy } from './core/portal/portal-title.strategy';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideRouter(routes, withComponentInputBinding()),
    provideHttpClient(withFetch(), withInterceptors([authInterceptor])),
    // Load the brand name before the first page renders, so the title bar and copy never flash the default.
    provideAppInitializer(() => inject(PortalConfigService).load()),
    { provide: TitleStrategy, useExisting: PortalTitleStrategy },
  ],
};
