import { Component } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { AuthService } from '../../services/auth.service';
import { MarcacionesPendientesService } from '../../services/marcaciones-pendientes.service';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './login.component.html',
  styleUrl: './login.component.css'
})
export class LoginComponent {
  form: { username: string; password: string } = {
    username: '',
    password: ''
  };
  isLoggedIn = false;
  isLoginFailed = false;
  errorMessage = '';
  pendientesEnCelular = 0;

  constructor(
    private authService: AuthService,
    private pendientesService: MarcacionesPendientesService,
    private router: Router
  ) { }

  ngOnInit(): void {
    this.pendientesEnCelular = this.pendientesService.totalEnElCelular();
    if (this.authService.isLoggedIn()) {
      this.isLoggedIn = true;
      this.router.navigate([this.authService.rutaInicio()]);
    }
  }

  onSubmit(): void {
    const { username, password } = this.form;

    this.authService.login(username, password).subscribe({
      next: data => {
        this.authService.saveUser(data);
        this.pendientesService.refrescar();
        this.isLoginFailed = false;
        this.isLoggedIn = true;
        this.router.navigate([this.authService.rutaInicio()]);
      },
      error: err => {
        this.errorMessage = !err.status
          ? 'Sin conexión: para iniciar sesión necesitas señal. Tus marcaciones guardadas no se pierden.'
          : (err.error && err.error.message) ? err.error.message : 'Credenciales incorrectas, por favor verifique.';
        this.isLoginFailed = true;
      }
    });
  }
}
