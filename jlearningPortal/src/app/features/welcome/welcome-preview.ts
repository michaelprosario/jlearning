import { Component } from '@angular/core';

/**
 * A decorative mock of the Recent list for the splash page hero. Hidden from assistive technology
 * because the benefits section says the same thing in words.
 */
@Component({
  selector: 'app-welcome-preview',
  templateUrl: './welcome-preview.html',
  styleUrl: './welcome-preview.scss',
  host: { 'aria-hidden': 'true' },
})
export class WelcomePreview {}
