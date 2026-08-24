import { TestBed } from '@angular/core/testing';

import { AsignacionTurnoService } from './asignacion-turno.service';

describe('AsignacionTurnoService', () => {
  let service: AsignacionTurnoService;

  beforeEach(() => {
    TestBed.configureTestingModule({});
    service = TestBed.inject(AsignacionTurnoService);
  });

  it('should be created', () => {
    expect(service).toBeTruthy();
  });
});
