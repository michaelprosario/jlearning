import { Component } from '@angular/core';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { LoginPage } from './login-page';

@Component({ template: '' })
class Blank {}

describe('LoginPage', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      imports: [LoginPage],
      providers: [
        provideRouter([{ path: '**', component: Blank }]),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });

  /** Lets awaited HTTP continuations run, then waits for rendering. */
  async function settle(fixture: { whenStable(): Promise<unknown> }): Promise<void> {
    for (let i = 0; i < 3; i++) {
      await new Promise((resolve) => setTimeout(resolve));
      await fixture.whenStable();
    }
  }

  function type(el: HTMLElement, selector: string, value: string): void {
    const input = el.querySelector<HTMLInputElement>(selector)!;
    input.value = value;
    input.dispatchEvent(new Event('input'));
  }

  it('shows required errors and does not call the API when empty', async () => {
    const fixture = TestBed.createComponent(LoginPage);
    await fixture.whenStable();
    const el = fixture.nativeElement as HTMLElement;

    el.querySelector('form')!.dispatchEvent(new Event('submit'));
    await fixture.whenStable();

    expect(el.textContent).toContain('Enter your username.');
    expect(el.textContent).toContain('Enter your password.');
    http.expectNone('/api/v1/auth/login');
  });

  it('shows the generic message on bad credentials', async () => {
    const fixture = TestBed.createComponent(LoginPage);
    await fixture.whenStable();
    const el = fixture.nativeElement as HTMLElement;
    type(el, '#login-username', 'alice');
    type(el, '#login-password', 'wrong password');

    el.querySelector('form')!.dispatchEvent(new Event('submit'));
    await fixture.whenStable();
    const req = http.expectOne('/api/v1/auth/login');
    expect(req.request.body).toEqual({ username: 'alice', password: 'wrong password' });
    req.flush(
      {
        success: false,
        data: null,
        errorType: 'UNAUTHORIZED',
        messages: ['Invalid username or password.'],
        validationErrors: [],
      },
      { status: 401, statusText: 'Unauthorized' },
    );
    await settle(fixture);

    expect(el.querySelector('[role="alert"]')?.textContent).toContain(
      'Invalid username or password.',
    );
  });

  it('sends admins to content sources after signing in', async () => {
    const fixture = TestBed.createComponent(LoginPage);
    await fixture.whenStable();
    const el = fixture.nativeElement as HTMLElement;
    const router = TestBed.inject(Router);
    type(el, '#login-username', 'admin');
    type(el, '#login-password', 'a long password');

    el.querySelector('form')!.dispatchEvent(new Event('submit'));
    await fixture.whenStable();
    http.expectOne('/api/v1/auth/login').flush({
      success: true,
      data: {
        accessToken: 't',
        tokenType: 'Bearer',
        expiresAt: new Date(Date.now() + 60_000).toISOString(),
        user: { id: 'a', username: 'admin', email: 'a@example.com', roles: ['ADMIN', 'LEARNER'] },
      },
      errorType: null,
      messages: [],
      validationErrors: [],
    });
    await settle(fixture);

    expect(router.url).toBe('/admin/content-sources');
  });
});
