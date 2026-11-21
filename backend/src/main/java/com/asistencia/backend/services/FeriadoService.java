package com.asistencia.backend.services;

import com.asistencia.backend.models.Feriado;
import com.asistencia.backend.repository.FeriadoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class FeriadoService {

    private final FeriadoRepository feriadoRepository;

    public FeriadoService(FeriadoRepository feriadoRepository) {
        this.feriadoRepository = feriadoRepository;
    }

    public List<Feriado> delAnio(int anio) {
        return feriadoRepository.findByFechaBetweenOrderByFechaAsc(LocalDate.of(anio, 1, 1), LocalDate.of(anio, 12, 31));
    }

    public Set<LocalDate> fechasDelMes(YearMonth mes) {
        return feriadoRepository.findByFechaBetweenOrderByFechaAsc(mes.atDay(1), mes.atEndOfMonth()).stream()
                .map(Feriado::getFecha).collect(Collectors.toSet());
    }

    public boolean esFeriado(LocalDate fecha) {
        return feriadoRepository.existsByFecha(fecha);
    }

    /** Agrega los feriados nacionales del Perú que falten en el año; devuelve cuántos se crearon. */
    @Transactional
    public int cargarNacionalesPeru(int anio) {
        int creados = 0;
        for (Map.Entry<LocalDate, String> f : nacionalesPeru(anio).entrySet()) {
            if (!feriadoRepository.existsByFecha(f.getKey())) {
                feriadoRepository.save(new Feriado(f.getKey(), f.getValue()));
                creados++;
            }
        }
        return creados;
    }

    /** Feriados nacionales del Perú (Ley 31788 y anteriores). Jueves y Viernes Santo dependen de la Pascua. */
    public static Map<LocalDate, String> nacionalesPeru(int anio) {
        LocalDate pascua = domingoDePascua(anio);
        Map<LocalDate, String> f = new LinkedHashMap<>();
        f.put(LocalDate.of(anio, 1, 1), "Año Nuevo");
        f.put(pascua.minusDays(3), "Jueves Santo");
        f.put(pascua.minusDays(2), "Viernes Santo");
        f.put(LocalDate.of(anio, 5, 1), "Día del Trabajo");
        f.put(LocalDate.of(anio, 6, 7), "Batalla de Arica y Día de la Bandera");
        f.put(LocalDate.of(anio, 6, 29), "San Pedro y San Pablo");
        f.put(LocalDate.of(anio, 7, 23), "Día de la Fuerza Aérea del Perú");
        f.put(LocalDate.of(anio, 7, 28), "Fiestas Patrias");
        f.put(LocalDate.of(anio, 7, 29), "Fiestas Patrias");
        f.put(LocalDate.of(anio, 8, 6), "Batalla de Junín");
        f.put(LocalDate.of(anio, 8, 30), "Santa Rosa de Lima");
        f.put(LocalDate.of(anio, 10, 8), "Combate de Angamos");
        f.put(LocalDate.of(anio, 11, 1), "Día de Todos los Santos");
        f.put(LocalDate.of(anio, 12, 8), "Inmaculada Concepción");
        f.put(LocalDate.of(anio, 12, 9), "Batalla de Ayacucho");
        f.put(LocalDate.of(anio, 12, 25), "Navidad");
        return f;
    }

    // Algoritmo de Meeus/Jones/Butcher para el calendario gregoriano
    static LocalDate domingoDePascua(int anio) {
        int a = anio % 19, b = anio / 100, c = anio % 100, d = b / 4, e = b % 4;
        int f = (b + 8) / 25, g = (b - f + 1) / 3, h = (19 * a + b - d - g + 15) % 30;
        int i = c / 4, k = c % 4, l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int mes = (h + l - 7 * m + 114) / 31;
        int dia = ((h + l - 7 * m + 114) % 31) + 1;
        return LocalDate.of(anio, mes, dia);
    }
}
