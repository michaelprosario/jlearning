import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { PortalConfigService } from './portal-config.service';

describe('PortalConfigService', () => {
  function setup() {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    return {
      service: TestBed.inject(PortalConfigService),
      http: TestBed.inject(HttpTestingController),
    };
  }

  it('defaults to jLearning', () => {
    expect(setup().service.name()).toBe('jLearning');
  });

  it('uses the name from the server', async () => {
    const { service, http } = setup();
    const loading = service.load();
    http.expectOne('/api/v1/portal-config').flush({ name: 'Acme Academy' });
    await loading;
    expect(service.name()).toBe('Acme Academy');
  });

  it('turns semantic search on only when the server says so', async () => {
    const { service, http } = setup();
    expect(service.semanticSearch()).toBe(false);
    const loading = service.load();
    http.expectOne('/api/v1/portal-config').flush({ name: 'jLearning', semanticSearch: true });
    await loading;
    expect(service.semanticSearch()).toBe(true);
  });

  it('keeps the default when the server fails', async () => {
    const { service, http } = setup();
    const loading = service.load();
    http.expectOne('/api/v1/portal-config').flush('nope', { status: 500, statusText: 'Error' });
    await loading;
    expect(service.name()).toBe('jLearning');
    expect(service.semanticSearch()).toBe(false);
  });
});
