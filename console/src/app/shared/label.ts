import { Pipe, PipeTransform } from '@angular/core';
import { statusLabel } from './status-badge';

/** Enum values such as IN_REVIEW as readable words: "In review". */
@Pipe({ name: 'label' })
export class LabelPipe implements PipeTransform {
  transform(value: string | null | undefined): string {
    return value ? statusLabel(value) : '-';
  }
}
