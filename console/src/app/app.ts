import { Component } from '@angular/core';
import { Shell } from './layout/shell';

@Component({
  selector: 'rc-root',
  imports: [Shell],
  template: '<rc-shell />',
})
export class App {}
