import { Component, computed, input } from '@angular/core';
import { ALL_LABELS } from '../core/labels';

@Component({
  selector: 'app-status-chip',
  standalone: true,
  template: `<span [class]="'chip chip--' + status()">{{ label() }}</span>`
})
export class StatusChipComponent {
  status = input.required<string>();
  label = computed(() => ALL_LABELS[this.status()] ?? this.status());
}
