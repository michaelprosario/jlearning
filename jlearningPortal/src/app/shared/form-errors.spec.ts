import { Injector, runInInjectionContext, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { form } from '@angular/forms/signals';
import { serverErrors } from './form-errors';

describe('serverErrors', () => {
  function makeForm() {
    return runInInjectionContext(TestBed.inject(Injector), () =>
      form(signal({ username: '', email: '' })),
    );
  }

  it('attaches each field error to its field', () => {
    const f = makeForm();
    const errors = serverErrors(f, {
      success: false,
      data: null,
      errorType: 'VALIDATION',
      messages: ['One or more fields are invalid.'],
      validationErrors: [
        { field: 'username', message: 'Username is already taken.' },
        { field: 'unknownField', message: 'Other problem.' },
      ],
    });

    expect(Array.isArray(errors)).toBe(true);
    const list = errors as readonly { fieldTree: unknown; message: string }[];
    expect(list[0].fieldTree).toBe(f.username);
    expect(list[1].fieldTree).toBe(f);
  });

  it('falls back to a form-level error when there are no field errors', () => {
    const f = makeForm();
    const error = serverErrors(f, {
      success: false,
      data: null,
      errorType: 'CONFLICT',
      messages: ['Changed by someone else.'],
      validationErrors: [],
    }) as { fieldTree: unknown; message: string };
    expect(error.fieldTree).toBe(f);
    expect(error.message).toBe('Changed by someone else.');
  });
});
