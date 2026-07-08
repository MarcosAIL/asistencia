import { Routes } from '@angular/router';
import { LoginComponent } from './components/login/login.component';
import { DashboardComponent } from './components/dashboard/dashboard.component';
import { DashboardHomeComponent } from './components/dashboard-home/dashboard-home.component';
import { UsersComponent } from './components/users/users.component';
import { SedesComponent } from './components/sedes/sedes.component';
import { RolesComponent } from './components/roles/roles.component';

export const routes: Routes = [
  { path: 'login', component: LoginComponent },
  { 
    path: 'dashboard', 
    component: DashboardComponent,
    children: [
      { path: 'home', component: DashboardHomeComponent },
      { path: 'users', component: UsersComponent },
      { path: 'sedes', component: SedesComponent },
      { path: 'roles', component: RolesComponent },
      { path: '', redirectTo: 'home', pathMatch: 'full' }
    ]
  },
  { path: '', redirectTo: 'dashboard', pathMatch: 'full' }
];
