import { Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { TranslocoDirective } from '@jsverse/transloco';
import { filter, map } from 'rxjs';

import { AppFooterComponent } from './core/app-footer/app-footer.component';
import { AuthService } from './core/auth.service';
import { LanguageSwitcherComponent } from './core/language-switcher/language-switcher.component';
import { MobileNavService } from './core/mobile-nav.service';
import { SidebarComponent } from './core/sidebar/sidebar.component';
import { SupportBubbleComponent } from './core/support-bubble/support-bubble.component';
import { ResourceBarComponent } from './features/universe/resource-bar.component';

@Component({
  selector: 'app-root',
  imports: [
    RouterOutlet,
    RouterLink,
    RouterLinkActive,
    SidebarComponent,
    ResourceBarComponent,
    LanguageSwitcherComponent,
    AppFooterComponent,
    SupportBubbleComponent,
    TranslocoDirective
  ],
  host: { '(document:keydown.escape)': 'mobileNav.close()' },
  templateUrl: './app.html',
  styleUrl: './app.css'
})
export class App {
  protected readonly auth = inject(AuthService);
  protected readonly mobileNav = inject(MobileNavService);
  private readonly router = inject(Router);

  private readonly currentUrl = toSignal(
    this.router.events.pipe(
      filter((event) => event instanceof NavigationEnd),
      map(() => this.router.url)
    ),
    { initialValue: this.router.url }
  );
  protected readonly isAdminArea = computed(() => this.currentUrl().startsWith('/admin'));

  logout(): void {
    this.auth.logout().subscribe(() => this.router.navigate(['/login']));
  }
}
