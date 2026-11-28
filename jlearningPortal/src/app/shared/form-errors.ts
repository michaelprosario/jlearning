import { FieldTree, TreeValidationResult, ValidationError } from '@angular/forms/signals';
import { ApiResult } from '../core/api/api.models';

/**
 * Turns server field errors into signal-form errors so each message shows next to its input.
 * Errors for fields the form doesn't have are attached to the form itself.
 */
export function serverErrors<T>(
  form: FieldTree<T>,
  result: ApiResult<unknown>,
): TreeValidationResult {
  if (result.validationErrors.length === 0) {
    return {
      kind: 'server',
      message: result.messages[0] ?? 'Something went wrong.',
      fieldTree: form,
    };
  }
  const fields = form as unknown as Record<string, FieldTree<unknown> | undefined>;
  return result.validationErrors.map((error): ValidationError.WithOptionalFieldTree => ({
    kind: 'server',
    message: error.message,
    fieldTree: fields[error.field] ?? form,
  }));
}
