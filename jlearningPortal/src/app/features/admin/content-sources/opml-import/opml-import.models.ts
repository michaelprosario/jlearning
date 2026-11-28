import { SOURCE_TYPE_LABELS, SourceType } from '../content-source.models';

/** Mirrors Core's `OpmlRowStatus` (ADM-04). */
export type OpmlRowStatus =
  'READY' | 'NAME_TAKEN' | 'ALREADY_REGISTERED' | 'DUPLICATE_IN_FILE' | 'INVALID';

export interface OpmlImportRow {
  readonly index: number;
  readonly name: string;
  readonly description: string | null;
  readonly feedUrl: string | null;
  /** A YouTube type, or null for RSS/Atom (decided when the feed is fetched). */
  readonly detectedType: SourceType | null;
  readonly status: OpmlRowStatus;
  readonly message: string | null;
}

export interface OpmlImportPreview {
  readonly documentTitle: string | null;
  readonly rows: readonly OpmlImportRow[];
  readonly counts: {
    readonly total: number;
    readonly ready: number;
    readonly nameTaken: number;
    readonly alreadyRegistered: number;
    readonly duplicateInFile: number;
    readonly invalid: number;
  };
}

/** Where a row is in the import. `none` means it hasn't been queued. */
export type ImportState = 'none' | 'waiting' | 'importing' | 'imported' | 'failed';

/** A server row plus what the admin decided and what happened when it was imported. */
export interface WizardRow extends OpmlImportRow {
  readonly included: boolean;
  /** The name to import with; starts as the server's name. */
  readonly editedName: string;
  readonly importState: ImportState;
  readonly error: string | null;
}

export type WizardStep = 'paste' | 'review' | 'import';

export const STATUS_LABELS: Record<OpmlRowStatus, string> = {
  READY: 'Ready',
  NAME_TAKEN: 'Name already used',
  ALREADY_REGISTERED: 'Already registered',
  DUPLICATE_IN_FILE: 'Duplicate in file',
  INVALID: 'Invalid',
};

export const IMPORT_STATE_LABELS: Record<ImportState, string> = {
  none: 'Skipped',
  waiting: 'Waiting',
  importing: 'Importing…',
  imported: 'Imported',
  failed: 'Failed',
};

/** Matches Core's `ContentSource.MAX_NAME_LENGTH`. */
export const MAX_NAME_LENGTH = 120;

export function typeLabel(type: SourceType | null): string {
  return type ? SOURCE_TYPE_LABELS[type] : 'RSS or Atom feed';
}

/** Rows the server says can be imported at all. */
export function isSelectable(row: OpmlImportRow): boolean {
  return row.status !== 'INVALID';
}

export function nameKey(name: string): string {
  return name.trim().toLowerCase();
}
