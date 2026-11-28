import { Component, computed, input } from '@angular/core';
import { FieldTree } from '@angular/forms/signals';

/**
 * Shows a field's validation messages once the user has interacted with it.
 * Give the input `aria-describedby` set to the same `errorId`.
 */
@Component({
  selector: 'app-field-error',
  template: `
    @if (visible()) {
      <p class="field-error" [id]="errorId()">
        @for (error of field()().errors(); track $index) {
          <span>{{ error.message ?? fallback(error.kind) }}</span>
        }
      </p>
    }
  `,
})
export class FieldError {
  readonly field = input.required<FieldTree<unknown>>();
  readonly errorId = input.required<string>();

  protected readonly visible = computed(
    () => this.field()().touched() && this.field()().errors().length > 0,
  );

  protected fallback(kind: string): string {
    switch (kind) {
      case 'required':
        return 'This field is required.';
      case 'email':
        return 'Enter a valid email address.';
      default:
        return 'This value is not valid.';
    }
  }
}
