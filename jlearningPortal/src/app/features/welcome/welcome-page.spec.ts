import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { WelcomePage } from './welcome-page';

describe('WelcomePage', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [WelcomePage],
      providers: [provideRouter([])],
    }).compileComponents();
  });

  async function render(): Promise<HTMLElement> {
    const fixture = TestBed.createComponent(WelcomePage);
    await fixture.whenStable();
    return fixture.nativeElement as HTMLElement;
  }

  it('has a single page heading', async () => {
    const el = await render();
    const headings = el.querySelectorAll('h1');
    expect(headings.length).toBe(1);
    expect(headings[0].textContent).toContain('Level up');
  });

  it('lists the platform benefits', async () => {
    const el = await render();
    const titles = [...el.querySelectorAll('.benefit__title')].map((h) => h.textContent?.trim());
    expect(titles).toContain('Curated, not crowdsourced');
    expect(titles.length).toBe(6);
  });

  it('links to registration and sign-in', async () => {
    const el = await render();
    const hrefs = [...el.querySelectorAll('a')].map((a) => a.getAttribute('href'));
    expect(hrefs).toContain('/register');
    expect(hrefs).toContain('/login');
  });

  it('hides the decorative preview from assistive technology', async () => {
    const el = await render();
    expect(el.querySelector('app-welcome-preview')?.getAttribute('aria-hidden')).toBe('true');
  });
});
