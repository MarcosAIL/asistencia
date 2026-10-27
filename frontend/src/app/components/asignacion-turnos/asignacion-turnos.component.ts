import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpClient } from '@angular/common/http';
import { AsignacionTurnoService } from '../../services/asignacion-turno.service';
import { TurnoService } from '../../services/turno.service';
import { PlantillaService, PlantillaHorario } from '../../services/plantilla.service';
import { environment } from '../../../environments/environment';

@Component({
  selector: 'app-asignacion-turnos',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './asignacion-turnos.component.html',
  styleUrls: ['./asignacion-turnos.component.css']
})
export class AsignacionTurnosComponent implements OnInit {
  activeTab: 'asignaciones' | 'volantes' | 'masiva' | 'plantillas' = 'asignaciones';

  asignaciones: any[] = [];
  asignacionesVolantes: any[] = [];
  usuarios: any[] = [];
  volantes: any[] = [];
  turnos: any[] = [];
  sedes: any[] = [];
  areas: any[] = [];
  plantillas: PlantillaHorario[] = [];

  loading = true;
  message = '';
  errorMessage = '';

  // Filtros
  filtroFecha: string = '';
  filtroUsuarioId: number | null = null;

  // Formulario Asignación Individual (Crear / Editar)
  isEditMode = false;
  editingId: number | null = null;
  form: any = {
    usuarioId: null,
    turnoId: null,
    fecha: new Date().toISOString().split('T')[0],
    sedeOverrideId: null,
    areaOverrideId: null,
    justificacion: ''
  };
  esDiaDescansoDetectado = false;
  diaDescansoTrabajador = '';

  // Formulario Planificación Masiva por Área (RF07)
  masivaForm: any = {
    areaId: null,
    plantillaId: null,
    turnoId: null,
    fechaInicio: new Date().toISOString().split('T')[0],
    fechaFin: new Date(new Date().setDate(new Date().getDate() + 30)).toISOString().split('T')[0],
    omitirDiasDescanso: true,
    justificacion: ''
  };
  trabajadoresEnAreaSeleccionada: any[] = [];

  // Formulario Plantillas de Horarios (RF08)
  showPlantillaModal = false;
  editingPlantillaId: number | null = null;
  plantillaForm: any = {
    nombre: '',
    descripcion: '',
    turnoId: null,
    diasLaborables: 'LUNES,MARTES,MIERCOLES,JUEVES,VIERNES,SABADO',
    diaDescanso: 'DOMINGO'
  };

  diasSemana = [
    { value: 'LUNES', label: 'Lunes' },
    { value: 'MARTES', label: 'Martes' },
    { value: 'MIERCOLES', label: 'Miércoles' },
    { value: 'JUEVES', label: 'Jueves' },
    { value: 'VIERNES', label: 'Viernes' },
    { value: 'SABADO', label: 'Sábado' },
    { value: 'DOMINGO', label: 'Domingo' }
  ];

  constructor(
    private asignacionService: AsignacionTurnoService,
    private turnoService: TurnoService,
    private plantillaService: PlantillaService,
    private http: HttpClient
  ) {}

  ngOnInit(): void {
    this.retrieveAll();
  }

  retrieveAll(): void {
    this.loading = true;
    this.retrieveAsignaciones();
    this.retrieveUsuarios();
    this.retrieveTurnos();
    this.retrieveSedes();
    this.retrieveAreas();
    this.retrievePlantillas();
  }

  retrieveAsignaciones(): void {
    this.asignacionService.getAll().subscribe({
      next: (data) => {
        this.asignaciones = data;
        this.asignacionesVolantes = data.filter((a: any) => 
          a.usuario?.roles?.some((r: any) => r.nombre === 'ROLE_VOLANTE')
        );
        this.loading = false;
      },
      error: (e) => {
        console.error(e);
        this.loading = false;
      }
    });
  }

  retrieveUsuarios(): void {
    this.http.get<any[]>(`${environment.apiUrl}/users?tipo=personal`).subscribe({
      next: (data) => {
        this.usuarios = data;
        this.volantes = data.filter((u: any) => 
          u.roles?.some((r: any) => r.nombre === 'ROLE_VOLANTE')
        );
        if (this.usuarios.length > 0 && !this.form.usuarioId) {
          this.form.usuarioId = this.usuarios[0].id;
          this.verificarDiaDescanso();
        }
      },
      error: (e) => console.error(e)
    });
  }

  retrieveTurnos(): void {
    this.turnoService.getAll().subscribe({
      next: (data) => {
        this.turnos = data;
        if (this.turnos.length > 0 && !this.form.turnoId) {
          this.form.turnoId = this.turnos[0].id;
        }
        if (this.turnos.length > 0 && !this.masivaForm.turnoId) {
          this.masivaForm.turnoId = this.turnos[0].id;
        }
      },
      error: (e) => console.error(e)
    });
  }

  retrieveSedes(): void {
    this.http.get<any[]>(`${environment.apiUrl}/sedes`).subscribe({
      next: (data) => this.sedes = data,
      error: (e) => console.error(e)
    });
  }

  retrieveAreas(): void {
    this.http.get<any[]>(`${environment.apiUrl}/areas`).subscribe({
      next: (data) => {
        this.areas = data;
        if (this.areas.length > 0 && !this.masivaForm.areaId) {
          this.masivaForm.areaId = this.areas[0].id;
          this.onAreaMasivaChange();
        }
      },
      error: (e) => console.error(e)
    });
  }

  retrievePlantillas(): void {
    this.plantillaService.getAll().subscribe({
      next: (data) => this.plantillas = data,
      error: (e) => console.error(e)
    });
  }

  switchTab(tab: 'asignaciones' | 'volantes' | 'masiva' | 'plantillas'): void {
    this.activeTab = tab;
    this.message = '';
    this.errorMessage = '';
    if (tab === 'volantes') {
      this.asignacionService.getVolantes().subscribe({
        next: (data) => this.asignacionesVolantes = data,
        error: (e) => console.error(e)
      });
    }
  }

  // --- RESTRICCIÓN DÍA DE DESCANSO (RF10) ---
  verificarDiaDescanso(): void {
    this.esDiaDescansoDetectado = false;
    this.diaDescansoTrabajador = '';

    if (!this.form.usuarioId || !this.form.fecha) return;

    const user = this.usuarios.find(u => u.id === Number(this.form.usuarioId));
    if (!user) return;

    const esVolante = user.roles?.some((r: any) => r.nombre === 'ROLE_VOLANTE');
    const descansoConfigurado = user.diaDescanso || (esVolante ? 'MARTES' : null);

    if (descansoConfigurado) {
      this.diaDescansoTrabajador = descansoConfigurado;
      const partes = this.form.fecha.split('-');
      const fechaObj = new Date(Number(partes[0]), Number(partes[1]) - 1, Number(partes[2]));
      const diasMap = ['DOMINGO', 'LUNES', 'MARTES', 'MIERCOLES', 'JUEVES', 'VIERNES', 'SABADO'];
      const diaSemanaFecha = diasMap[fechaObj.getDay()];

      if (diaSemanaFecha === descansoConfigurado.toUpperCase()) {
        this.esDiaDescansoDetectado = true;
      }
    }
  }

  onFechaChange(): void {
    this.verificarDiaDescanso();
  }

  onUsuarioChange(): void {
    this.verificarDiaDescanso();
  }

  saveAsignacion(): void {
    this.message = '';
    this.errorMessage = '';

    if (this.esDiaDescansoDetectado && (!this.form.justificacion || this.form.justificacion.trim() === '')) {
      this.errorMessage = `¡ATENCIÓN RESTRICTIVA (RF10)! La fecha seleccionada coincide con el día de descanso preferencial (${this.diaDescansoTrabajador}) del trabajador volante. Debes ingresar obligatoriamente una justificación detallada antes de continuar.`;
      return;
    }

    if (this.isEditMode && this.editingId) {
      this.asignacionService.update(this.editingId, this.form).subscribe({
        next: (res) => {
          this.message = res;
          this.resetForm();
          this.retrieveAsignaciones();
        },
        error: (e) => {
          this.errorMessage = e.error || 'Error al actualizar asignación';
        }
      });
    } else {
      this.asignacionService.create(this.form).subscribe({
        next: (res) => {
          this.message = res;
          this.resetForm();
          this.retrieveAsignaciones();
        },
        error: (e) => {
          this.errorMessage = e.error || 'Error al crear asignación';
        }
      });
    }
  }

  editAsignacion(asig: any): void {
    this.isEditMode = true;
    this.editingId = asig.id;
    this.form = {
      usuarioId: asig.usuario?.id,
      turnoId: asig.turno?.id,
      fecha: asig.fecha,
      sedeOverrideId: asig.sedeOverride?.id || null,
      areaOverrideId: asig.areaOverride?.id || null,
      justificacion: asig.justificacion || ''
    };
    this.verificarDiaDescanso();
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  deleteAsignacion(id: number): void {
    if (confirm('¿Estás seguro de eliminar esta asignación de turno?')) {
      this.asignacionService.delete(id).subscribe({
        next: (res) => {
          this.message = res;
          this.retrieveAsignaciones();
        },
        error: (e) => {
          this.errorMessage = e.error || 'Error al eliminar';
        }
      });
    }
  }

  resetForm(): void {
    this.isEditMode = false;
    this.editingId = null;
    this.form = {
      usuarioId: this.usuarios[0]?.id || null,
      turnoId: this.turnos[0]?.id || null,
      fecha: new Date().toISOString().split('T')[0],
      sedeOverrideId: null,
      areaOverrideId: null,
      justificacion: ''
    };
    this.verificarDiaDescanso();
  }

  // --- PLANIFICACIÓN MASIVA (RF07) ---
  onAreaMasivaChange(): void {
    if (!this.masivaForm.areaId) return;
    this.trabajadoresEnAreaSeleccionada = this.usuarios.filter(u => 
      u.areas?.some((a: any) => a.id === Number(this.masivaForm.areaId))
    );
  }

  // RF08: la plantilla fija el turno y los días laborables (el backend omite los días no laborables)
  get plantillaMasivaSeleccionada(): PlantillaHorario | undefined {
    return this.plantillas.find(p => p.id === this.masivaForm.plantillaId);
  }

  onPlantillaMasivaChange(): void {
    const plantilla = this.plantillaMasivaSeleccionada;
    if (plantilla) {
      this.aplicarPlantillaAMasiva(plantilla);
    }
  }

  aplicarPlantillaAMasiva(plantilla: PlantillaHorario): void {
    this.masivaForm.plantillaId = plantilla.id;
    this.masivaForm.turnoId = plantilla.turno.id;
    this.masivaForm.omitirDiasDescanso = true;
  }

  ejecutarPlanificacionMasiva(): void {
    this.message = '';
    this.errorMessage = '';

    if (!this.masivaForm.areaId || !this.masivaForm.turnoId) {
      alert('Debe seleccionar área y turno.');
      return;
    }

    if (this.trabajadoresEnAreaSeleccionada.length === 0) {
      alert('El área seleccionada no tiene trabajadores asignados.');
      return;
    }

    this.asignacionService.planificarMasiva(this.masivaForm).subscribe({
      next: (res) => {
        this.message = res;
        this.retrieveAsignaciones();
        this.switchTab('asignaciones');
      },
      error: (e) => {
        this.errorMessage = e.error || 'Error al ejecutar planificación masiva';
      }
    });
  }

  // --- PLANTILLAS DE HORARIOS (RF08) ---
  openPlantillaModal(plantilla?: PlantillaHorario): void {
    if (plantilla && plantilla.id) {
      this.editingPlantillaId = plantilla.id;
      this.plantillaForm = {
        nombre: plantilla.nombre,
        descripcion: plantilla.descripcion || '',
        turnoId: plantilla.turno.id,
        diasLaborables: plantilla.diasLaborables,
        diaDescanso: plantilla.diaDescanso
      };
    } else {
      this.editingPlantillaId = null;
      this.plantillaForm = {
        nombre: '',
        descripcion: '',
        turnoId: this.turnos[0]?.id || null,
        diasLaborables: 'LUNES,MARTES,MIERCOLES,JUEVES,VIERNES,SABADO',
        diaDescanso: 'DOMINGO'
      };
    }
    this.showPlantillaModal = true;
  }

  closePlantillaModal(): void {
    this.showPlantillaModal = false;
  }

  savePlantilla(): void {
    if (!this.plantillaForm.nombre || !this.plantillaForm.turnoId) {
      alert('Complete los campos obligatorios.');
      return;
    }

    if (this.editingPlantillaId) {
      this.plantillaService.update(this.editingPlantillaId, this.plantillaForm).subscribe({
        next: () => {
          this.closePlantillaModal();
          this.retrievePlantillas();
        },
        error: (e) => alert('Error al actualizar plantilla: ' + (e.error || e.message))
      });
    } else {
      this.plantillaService.create(this.plantillaForm).subscribe({
        next: () => {
          this.closePlantillaModal();
          this.retrievePlantillas();
        },
        error: (e) => alert('Error al crear plantilla: ' + (e.error || e.message))
      });
    }
  }

  deletePlantilla(p: PlantillaHorario): void {
    if (!p.id) return;
    if (confirm(`¿Desactivar la plantilla "${p.nombre}"?`)) {
      this.plantillaService.delete(p.id).subscribe({
        next: () => this.retrievePlantillas(),
        error: () => alert('Error al desactivar plantilla')
      });
    }
  }

  get asignacionesFiltradas(): any[] {
    return this.asignaciones.filter(a => {
      const cumpleFecha = !this.filtroFecha || a.fecha === this.filtroFecha;
      const cumpleUsuario = !this.filtroUsuarioId || a.usuario?.id === Number(this.filtroUsuarioId);
      return cumpleFecha && cumpleUsuario;
    });
  }
}
