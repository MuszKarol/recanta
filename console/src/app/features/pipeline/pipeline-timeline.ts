import { DatePipe } from '@angular/common';
import { Component, computed, input } from '@angular/core';
import { PipelineRun } from '../../core/api/pipeline';
import { StatusBadge } from '../../shared/status-badge';
import { stageLabel, timeline } from './pipeline-rules';

@Component({
  selector: 'rc-pipeline-timeline',
  imports: [DatePipe, StatusBadge],
  template: `
    <div class="d-flex align-items-center gap-2 mb-2">
      <rc-status [value]="run().state" />
      @if (run().stalledSince; as since) {
        <span class="small text-danger">stalled since {{ since | date: 'yyyy-MM-dd HH:mm' }}</span>
      }
    </div>
    <ol class="list-unstyled small mb-0">
      @for (t of steps(); track t.step.stage) {
        <li class="d-flex gap-3 mb-1">
          <span class="text-nowrap mono">{{ t.step.at | date: 'HH:mm:ss' }}</span>
          <span class="fw-semibold" style="min-width: 6rem">{{ label(t.step.stage) }}</span>
          <span class="text-secondary">{{ t.step.detail }}</span>
          @if (t.took) {
            <span class="ms-auto text-secondary text-nowrap">+{{ t.took }}</span>
          }
        </li>
      }
    </ol>
  `,
})
export class PipelineTimeline {
  readonly run = input.required<PipelineRun>();
  protected readonly steps = computed(() => timeline(this.run().steps));
  protected readonly label = stageLabel;
}
