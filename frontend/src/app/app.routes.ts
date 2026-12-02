import { Routes } from '@angular/router';
import { LoginComponent } from './components/login/login.component';
import { DashboardComponent } from './components/dashboard/dashboard.component';
import { DashboardHomeComponent } from './components/dashboard-home/dashboard-home.component';
import { UsersComponent } from './components/users/users.component';
import { SedesComponent } from './components/sedes/sedes.component';
import { AreasComponent } from './components/areas/areas.component';
import { RolesComponent } from './components/roles/roles.component';
import { PermisosComponent } from './components/permisos/permisos.component';
import { PersonalComponent } from './components/personal/personal.component';
import { authGuard } from './helpers/auth.guard';

import { TurnosComponent } from './components/turnos/turnos.component';
import { AsignacionTurnosComponent } from './components/asignacion-turnos/asignacion-turnos.component';
import { MarcacionComponent } from './components/marcacion/marcacion.component';
import { IncidenciasComponent } from './components/incidencias/incidencias.component';
import { AsistenciasManualesComponent } from './components/asistencias-manuales/asistencias-manuales.component';
import { ReportesComponent } from './components/reportes/reportes.component';
import { QrSedeComponent } from './components/qr-sede/qr-sede.component';
import { RespaldosComponent } from './components/respaldos/respaldos.component';

export const routes: Routes = [
  { path: 'login', component: LoginComponent },
  { path: 'marcacion', component: MarcacionComponent, canActivate: [authGuard] },
  { 
    path: 'dashboard', 
    component: DashboardComponent,
    canActivate: [authGuard],
    children: [
      { path: 'home', component: DashboardHomeComponent },
      { path: 'personal', component: PersonalComponent, canActivate: [authGuard] },
      { path: 'usuarios', component: UsersComponent, canActivate: [authGuard] },
      { path: 'sedes', component: SedesComponent, canActivate: [authGuard] },
      { path: 'areas', component: AreasComponent, canActivate: [authGuard] },
      { path: 'turnos', component: TurnosComponent, canActivate: [authGuard] },
      { path: 'asignacion-turnos', component: AsignacionTurnosComponent, canActivate: [authGuard] },
      { path: 'incidencias', component: IncidenciasComponent, canActivate: [authGuard] },
      { path: 'asistencias-manuales', component: AsistenciasManualesComponent, canActivate: [authGuard] },
      { path: 'reportes', component: ReportesComponent, canActivate: [authGuard] },
      { path: 'qr-sede', component: QrSedeComponent, canActivate: [authGuard] },
      { path: 'qr-kiosco', redirectTo: 'qr-sede' }, // dirección anterior
      { path: 'respaldos', component: RespaldosComponent, canActivate: [authGuard] },
      { path: 'seguridad/roles', component: RolesComponent, canActivate: [authGuard] },
      { path: 'seguridad/permisos', component: PermisosComponent, canActivate: [authGuard] },
      { path: '', redirectTo: 'home', pathMatch: 'full' }
    ]
  },
  { path: '', redirectTo: 'dashboard', pathMatch: 'full' }
];
