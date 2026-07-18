import { Routes } from '@angular/router';
import { LoginComponent } from './components/login/login.component';
import { DashboardComponent } from './components/dashboard/dashboard.component';
import { DashboardHomeComponent } from './components/dashboard-home/dashboard-home.component';
import { UsersComponent } from './components/users/users.component';
import { SedesComponent } from './components/sedes/sedes.component';
import { RolesComponent } from './components/roles/roles.component';
import { PermisosComponent } from './components/permisos/permisos.component';
import { PersonalComponent } from './components/personal/personal.component';
import { authGuard } from './helpers/auth.guard';

export const routes: Routes = [
  { path: 'login', component: LoginComponent },
  { 
    path: 'dashboard', 
    component: DashboardComponent,
    canActivate: [authGuard],
    children: [
      { path: 'home', component: DashboardHomeComponent },
      { path: 'personal', component: PersonalComponent, canActivate: [authGuard] },
      { path: 'usuarios', component: UsersComponent, canActivate: [authGuard] },
      { path: 'sedes', component: SedesComponent, canActivate: [authGuard] },
      { path: 'seguridad/roles', component: RolesComponent, canActivate: [authGuard] },
      { path: 'seguridad/permisos', component: PermisosComponent, canActivate: [authGuard] },
      { path: '', redirectTo: 'home', pathMatch: 'full' }
    ]
  },
  { path: '', redirectTo: 'dashboard', pathMatch: 'full' }
];
