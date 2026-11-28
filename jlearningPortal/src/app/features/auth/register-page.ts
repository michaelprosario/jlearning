import { Component, inject, signal } from '@angular/core';
import {
  FormField,
  email,
  form,
  maxLength,
  minLength,
  pattern,
  required,
  submit,
  validate,
} from '@angular/forms/signals';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { FieldError } from '../../shared/field-error';
import { serverErrors } from '../../shared/form-errors';

interface RegisterModel {
  username: string;
  email: string;
  password: string;
  confirmPassword: string;
}

/** LRN-01: create a learner account, then sign in. The server re-checks every rule. */
@Component({
  selector: 'app-register-page',
  imports: [FormField, FieldError, RouterLink],
  templateUrl: './register-page.html',
})
export class RegisterPage {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected readonly model = signal<RegisterModel>({
    username: '',
    email: '',
    password: '',
    confirmPassword: '',
  });

  protected readonly registerForm = form(this.model, (path) => {
    required(path.username, { message: 'Choose a username.' });
    minLength(path.username, 3, { message: 'Username must be at least 3 characters.' });
    maxLength(path.username, 32, { message: 'Username must be at most 32 characters.' });
    pattern(path.username, /^[A-Za-z0-9._-]*$/, {
      message: "Use only letters, digits, '.', '_' and '-'.",
    });
    required(path.email, { message: 'Enter your email address.' });
    email(path.email, { message: 'Enter a valid email address.' });
    required(path.password, { message: 'Choose a password.' });
    minLength(path.password, 12, { message: 'Password must be at least 12 characters.' });
    required(path.confirmPassword, { message: 'Confirm your password.' });
    validate(path.confirmPassword, ({ value, valueOf }) =>
      value() && value() !== valueOf(path.password)
        ? { kind: 'mismatch', message: 'Passwords do not match.' }
        : undefined,
    );
  });

  protected readonly formError = signal<string | null>(null);

  protected async onSubmit(event: Event): Promise<void> {
    event.preventDefault();
    this.formError.set(null);
    await submit(this.registerForm, async (f) => {
      const { username, email: address, password } = this.model();
      const registered = await this.auth.register(username, address, password);
      if (!registered.success) {
        if (registered.validationErrors.length === 0) {
          this.formError.set(registered.messages[0] ?? 'Registration failed.');
          return undefined;
        }
        return serverErrors(f, registered);
      }
      const signedIn = await this.auth.login(username, password);
      await this.router.navigateByUrl(signedIn.success ? '/' : '/login');
      return undefined;
    });
  }
}
