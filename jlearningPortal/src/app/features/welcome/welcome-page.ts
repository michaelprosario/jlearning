import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { PortalConfigService } from '../../core/portal/portal-config.service';
import { WelcomePreview } from './welcome-preview';

interface Benefit {
  readonly title: string;
  readonly body: string;
  /** SVG path data for a 24×24 stroked icon. */
  readonly icon: string;
}

interface Step {
  readonly title: string;
  readonly body: string;
}

/**
 * Splash page shown at `/` to signed-out visitors: what jLearning is, why it helps software
 * developers, and a way in. Signed-in learners never match this route; they get Recent instead.
 */
@Component({
  selector: 'app-welcome-page',
  imports: [RouterLink, WelcomePreview],
  templateUrl: './welcome-page.html',
  styleUrl: './welcome-page.scss',
})
export class WelcomePage {
  protected readonly portalName = inject(PortalConfigService).name;

  protected readonly benefits: readonly Benefit[] = [
    {
      title: 'One library, every format',
      body: 'Tech talks from YouTube channels and playlists sit next to podcast episodes from RSS and Atom feeds. One place to look instead of ten tabs.',
      icon: 'M4 6h16M4 12h16M4 18h10',
    },
    {
      title: 'Curated, not crowdsourced',
      body: 'Sources are chosen by people who care about quality, so your feed is engineering signal, not clickbait.',
      icon: 'M12 3l2.6 5.3 5.9.9-4.3 4.1 1 5.8L12 16.4 6.8 19.1l1-5.8L3.5 9.2l5.9-.9z',
    },
    {
      title: 'Fresh every day',
      body: 'New episodes are imported automatically every day. Open the Recent page and see what just shipped.',
      icon: 'M12 7v5l3 2M21 12a9 9 0 1 1-9-9 9 9 0 0 1 9 9z',
    },
    {
      title: 'Find it in seconds',
      body: 'Search by topic, title, tag or source, then narrow to video or audio to match where you are.',
      icon: 'M11 18a7 7 0 1 1 0-14 7 7 0 0 1 0 14zM21 21l-5-5',
    },
    {
      title: 'Build your learning queue',
      body: 'Bookmark anything worth your time. Your list is waiting whenever you have a gap between meetings.',
      icon: 'M6 3h12v18l-6-4-6 4z',
    },
    {
      title: 'Play it right here',
      body: 'Watch embedded videos or listen in the built-in audio player, on your laptop or on your phone during the commute.',
      icon: 'M8 5v14l11-7z',
    },
  ];

  protected readonly steps: readonly Step[] = [
    {
      title: 'Create a free account',
      body: 'A username and password. That is all it takes.',
    },
    {
      title: 'Browse or search',
      body: 'Start with what is new today, or search for the topic you are stuck on.',
    },
    {
      title: 'Bookmark and play',
      body: 'Save the good ones and press play when you have the time.',
    },
  ];
}
