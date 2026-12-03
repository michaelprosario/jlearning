import { DatePipe } from '@angular/common';
import { Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { LogOutcomeBadge } from './log-outcome-badge';
import { FAILURE_STAGE_LABELS, IngestionLogEntry, runLabel } from './ingestion.models';

/**
 * ADM-05: rows of the ingestion log. Used by the log page and by run detail, which hides the Run
 * column. Feed titles and reasons are untrusted, so they are only ever interpolated.
 */
@Component({
  selector: 'app-ingestion-log-table',
  imports: [DatePipe, RouterLink, LogOutcomeBadge],
  template: `
    <div class="table-wrap" tabindex="0" role="region" [attr.aria-label]="label()">
      <table class="table">
        <caption class="visually-hidden">
          {{
            label()
          }}, newest first
        </caption>
        <thead>
          <tr>
            <th scope="col">Time</th>
            @if (showSource()) {
              <th scope="col">Source</th>
            }
            <th scope="col">Item</th>
            <th scope="col">Outcome</th>
            <th scope="col">Reason</th>
            @if (showRun()) {
              <th scope="col">Run</th>
            }
          </tr>
        </thead>
        <tbody>
          @for (entry of entries(); track entry.id) {
            <tr>
              <td>
                <time [attr.datetime]="entry.occurredAt">{{
                  entry.occurredAt | date: 'medium'
                }}</time>
              </td>
              @if (showSource()) {
                <td>{{ entry.sourceName }}</td>
              }
              <th scope="row">
                @if (entry.outcome === 'SOURCE_FAILED') {
                  <span class="cell-title">Whole feed</span>
                } @else if (entry.contentItemId) {
                  <a class="cell-title" [routerLink]="['/podcasts', entry.contentItemId]">{{
                    entry.itemTitle ?? 'Untitled entry'
                  }}</a>
                } @else {
                  <span class="cell-title">{{ entry.itemTitle ?? 'Unknown entry' }}</span>
                }
                @if (entry.externalId) {
                  <span class="cell-sub">{{ entry.externalId }}</span>
                }
              </th>
              <td><app-log-outcome-badge [outcome]="entry.outcome" /></td>
              <td>
                @if (entry.failureStage) {
                  <span class="cell-title text-danger">{{ stageLabels[entry.failureStage] }}</span>
                }
                @if (entry.reason) {
                  <span class="cell-sub">{{ entry.reason }}</span>
                }
              </td>
              @if (showRun()) {
                <td>
                  <a [routerLink]="['/admin/ingestion/runs', entry.runId]">{{
                    runLabel(entry.trigger, entry.runScope)
                  }}</a>
                </td>
              }
            </tr>
          }
        </tbody>
      </table>
    </div>
  `,
})
export class IngestionLogTable {
  readonly entries = input.required<readonly IngestionLogEntry[]>();
  readonly label = input('Ingestion log');
  readonly showRun = input(true);
  readonly showSource = input(true);

  protected readonly stageLabels = FAILURE_STAGE_LABELS;
  protected readonly runLabel = runLabel;
}
