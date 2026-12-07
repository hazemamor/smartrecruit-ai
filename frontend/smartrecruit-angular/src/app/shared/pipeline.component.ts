import { Component, computed, input } from '@angular/core';
import { APPLICATION_LABEL, PIPELINE } from '../core/labels';
import { ApplicationStatus } from '../core/models';
import { StatusChipComponent } from './status-chip.component';

/** Représente la progression d'une candidature dans le parcours de recrutement. */
@Component({
  selector: 'app-pipeline',
  standalone: true,
  imports: [StatusChipComponent],
  template: `
    @if (index() >= 0) {
      <div class="pipe" role="img" [attr.aria-label]="'Étape : ' + label()">
        @for (s of steps; track s; let i = $index) {
          <span class="seg" [class.on]="i < index()" [class.now]="i === index()"></span>
        }
      </div>
      <span class="pipe-label">{{ label() }}</span>
    } @else {
      <app-status-chip [status]="status()" />
    }`
})
export class PipelineComponent {
  status = input.required<ApplicationStatus>();
  steps = PIPELINE;
  index = computed(() => PIPELINE.indexOf(this.status()));
  label = computed(() => APPLICATION_LABEL[this.status()]);
}
