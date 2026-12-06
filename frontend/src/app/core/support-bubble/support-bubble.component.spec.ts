import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { TranslocoTestingModule } from '@jsverse/transloco';
import { of, throwError } from 'rxjs';

import { MessagesApiService } from '../../features/messages/messages-api.service';
import { VersionService } from '../version.service';
import { SupportBubbleComponent } from './support-bubble.component';

describe('SupportBubbleComponent', () => {
  let sendSupport: ReturnType<typeof vi.fn>;

  async function setup(sendSupportImpl: ReturnType<typeof vi.fn> = vi.fn(() => of(undefined))) {
    sendSupport = sendSupportImpl;
    await TestBed.configureTestingModule({
      imports: [
        SupportBubbleComponent,
        TranslocoTestingModule.forRoot({ langs: { en: {} }, translocoConfig: { availableLangs: ['en'], defaultLang: 'en' } })
      ],
      providers: [
        { provide: MessagesApiService, useValue: { sendSupport } },
        { provide: VersionService, useValue: { getVersion: () => of('0.1.0-beta.1') } },
        { provide: Router, useValue: { url: '/fleet' } }
      ]
    }).compileComponents();

    const fixture = TestBed.createComponent(SupportBubbleComponent);
    fixture.detectChanges();
    return fixture;
  }

  function component(fixture: Awaited<ReturnType<typeof setup>>) {
    return fixture.componentInstance as unknown as {
      open: () => boolean;
      sent: () => boolean;
      errorMessage: () => string | null;
      form: { setValue(v: { subject: string; body: string }): void; getRawValue(): { subject: string; body: string } };
      toggle(): void;
      close(): void;
      submit(): void;
    };
  }

  it('starts closed and toggles the panel open and shut', async () => {
    const fixture = await setup();
    const c = component(fixture);
    expect(c.open()).toBe(false);
    expect(fixture.nativeElement.querySelector('.support-panel')).toBeNull();

    c.toggle();
    fixture.detectChanges();
    expect(c.open()).toBe(true);
    expect(fixture.nativeElement.querySelector('.support-panel')).not.toBeNull();

    c.toggle();
    expect(c.open()).toBe(false);
  });

  it('sends the request with page and version context, then shows the confirmation', async () => {
    const fixture = await setup();
    const c = component(fixture);
    c.toggle();
    c.form.setValue({ subject: '  Flotte hängt ', body: 'Meine Flotte kommt nicht an.' });

    c.submit();

    expect(sendSupport).toHaveBeenCalledTimes(1);
    const request = sendSupport.mock.calls[0][0];
    expect(request.subject).toBe('Flotte hängt');
    expect(request.body).toBe('Meine Flotte kommt nicht an.');
    expect(request.context).toContain('Page: /fleet');
    expect(request.context).toContain('Version: 0.1.0-beta.1');
    expect(c.sent()).toBe(true);
    expect(c.form.getRawValue().body).toBe('');
  });

  it('sends a blank subject as null and does nothing without a body', async () => {
    const fixture = await setup();
    const c = component(fixture);

    c.submit();
    expect(sendSupport).not.toHaveBeenCalled();

    c.form.setValue({ subject: ' ', body: 'Hilfe' });
    c.submit();
    expect(sendSupport.mock.calls[0][0].subject).toBeNull();
  });

  it('shows the server error message when sending fails', async () => {
    const fixture = await setup(vi.fn(() => throwError(() => ({ error: { message: 'No support contact available' } }))));
    const c = component(fixture);
    c.form.setValue({ subject: '', body: 'Hilfe' });

    c.submit();

    expect(c.errorMessage()).toBe('No support contact available');
    expect(c.sent()).toBe(false);
  });

  it('closes on Escape', async () => {
    const fixture = await setup();
    const c = component(fixture);
    c.toggle();

    fixture.nativeElement.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));

    expect(c.open()).toBe(false);
  });
});
