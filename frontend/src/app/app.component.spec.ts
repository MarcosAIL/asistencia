import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AppComponent } from './app.component';
import { ToastService } from './services/toast.service';

describe('AppComponent', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [AppComponent],
      providers: [provideRouter([])]
    }).compileComponents();
  });

  it('muestra los avisos flotantes en cualquier pantalla', () => {
    const fixture = TestBed.createComponent(AppComponent);
    TestBed.inject(ToastService).exito('Asistencia registrada');
    fixture.detectChanges();

    const aviso = (fixture.nativeElement as HTMLElement).querySelector('app-toasts [role="status"]');
    expect(aviso?.textContent).toContain('Asistencia registrada');
  });
});
