import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { AppComponent } from './app.component';
import { ToastService } from './services/toast.service';
import { AuthService } from './services/auth.service';

describe('AppComponent', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [AppComponent],
      // El modal de cambio de contraseña usa AuthService, que necesita HttpClient
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()]
    }).compileComponents();
  });

  afterEach(() => TestBed.inject(AuthService).cambioPassword$.next(null));

  it('pide cambiar la contraseña inicial con un modal que no se puede cerrar', () => {
    const fixture = TestBed.createComponent(AppComponent);
    TestBed.inject(AuthService).cambioPassword$.next('obligatorio');
    fixture.detectChanges();

    const modal = (fixture.nativeElement as HTMLElement).querySelector('app-cambio-password [role="dialog"]');
    expect(modal?.textContent).toContain('Crea tu propia contraseña');
    expect(modal?.textContent).not.toContain('Cancelar');
  });

  it('muestra los avisos flotantes en cualquier pantalla', () => {
    const fixture = TestBed.createComponent(AppComponent);
    TestBed.inject(ToastService).exito('Asistencia registrada');
    fixture.detectChanges();

    const aviso = (fixture.nativeElement as HTMLElement).querySelector('app-toasts [role="status"]');
    expect(aviso?.textContent).toContain('Asistencia registrada');
  });
});
