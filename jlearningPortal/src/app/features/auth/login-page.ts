import { Component, computed, inject, input, signal } from '@angular/core';
import { FormField, form, required, submit } from '@angular/forms/signals';
import { Router, RouterLink } from '@angular/router';
import { PortalConfigService } from '../../core/portal/portal-config.service';
import { AuthService } from '../../core/auth/auth.service';
import { FieldError } from '../../shared/field-error';

interface LoginModel {
  username: string;
  password: string;
}

/** LRN-02: sign in with username and password. */
@Component({
  selector: 'app-login-page',
  imports: [FormField, FieldError, RouterLink],
  template: `
    <section class="auth-card" aria-labelledby="login-title">
      <h1 id="login-title">Sign in</h1>
      @if (expired()) {
        <p class="alert alert--info" role="status">Your session has ended. Please sign in again.</p>
      }
      @if (formError(); as message) {
        <p class="alert alert--error" role="alert">{{ message }}</p>
      }
      <form novalidate (submit)="onSubmit($event)">
        <div class="field">
          <label for="login-username">Username</label>
          <input
            id="login-username"
            autocomplete="username"
            [formField]="loginForm.username"
            [attr.aria-invalid]="loginForm.username().touched() && loginForm.username().invalid()"
            aria-describedby="login-username-error"
          />
          <app-field-error [field]="loginForm.username" errorId="login-username-error" />
        </div>
        <div class="field">
          <label for="login-password">Password</label>
          <input
            id="login-password"
            type="password"
            autocomplete="current-password"
            [formField]="loginForm.password"
            [attr.aria-invalid]="loginForm.password().touched() && loginForm.password().invalid()"
            aria-describedby="login-password-error"
          />
          <app-field-error [field]="loginForm.password" errorId="login-password-error" />
        </div>
        <button
          class="button button--primary button--block"
          type="submit"
          [disabled]="loginForm().submitting()"
        >
          {{ loginForm().submitting() ? 'Signing in…' : 'Sign in' }}
        </button>
      </form>
      <p class="auth-card__footer">
        New to {{ portalName() }}? <a routerLink="/register">Create an account</a>
      </p>
    </section>
  `,
})
export class LoginPage {
  protected readonly portalName = inject(PortalConfigService).name;
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  /** Bound from the query string by the router. */
  readonly returnUrl = input<string>();
  readonly expired = input<string>();

  protected readonly model = signal<LoginModel>({ username: '', password: '' });
  protected readonly loginForm = form(this.model, (path) => {
    required(path.username, { message: 'Enter your username.' });
    required(path.password, { message: 'Enter your password.' });
  });
  private readonly serverMessage = signal<string | null>(null);
  protected readonly formError = computed(() => this.serverMessage());

  protected async onSubmit(event: Event): Promise<void> {
    event.preventDefault();
    this.serverMessage.set(null);
    await submit(this.loginForm, async () => {
      const { username, password } = this.model();
      const result = await this.auth.login(username, password);
      if (!result.success) {
        // Never say which of username or password was wrong.
        this.serverMessage.set(result.messages[0] ?? 'Invalid username or password.');
        return undefined;
      }
      const fallback = result.data?.user.roles.includes('ADMIN') ? '/admin/content-sources' : '/';
      await this.router.navigateByUrl(safeReturnUrl(this.returnUrl()) ?? fallback);
      return undefined;
    });
  }
}

/** Only same-app paths are followed, so a crafted link can't redirect off-site. */
function safeReturnUrl(url: string | undefined): string | null {
  return url && url.startsWith('/') && !url.startsWith('//') && !url.startsWith('/login')
    ? url
    : null;
}
