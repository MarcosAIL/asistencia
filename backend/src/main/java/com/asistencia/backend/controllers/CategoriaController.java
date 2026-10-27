package com.asistencia.backend.controllers;

import com.asistencia.backend.models.Categoria;
import com.asistencia.backend.repository.CategoriaRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/api/categorias")
public class CategoriaController {

    @Autowired
    private CategoriaRepository categoriaRepository;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public List<Categoria> getAllCategorias() {
        return categoriaRepository.findAll();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SUPERVISOR')")
    public ResponseEntity<?> getCategoriaById(@PathVariable Long id) {
        Optional<Categoria> catOpt = categoriaRepository.findById(id);
        if (catOpt.isPresent()) {
            return ResponseEntity.ok(catOpt.get());
        }
        return ResponseEntity.notFound().build();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> createCategoria(@RequestBody Categoria categoria) {
        categoriaRepository.save(categoria);
        return ResponseEntity.ok("Categoría registrada exitosamente!");
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> updateCategoria(@PathVariable Long id, @RequestBody Categoria updatedCategoria) {
        Optional<Categoria> catOpt = categoriaRepository.findById(id);
        if (catOpt.isPresent()) {
            Categoria categoria = catOpt.get();
            categoria.setNombre(updatedCategoria.getNombre());
            categoria.setDescripcion(updatedCategoria.getDescripcion());
            categoriaRepository.save(categoria);
            return ResponseEntity.ok("Categoría actualizada exitosamente!");
        }
        return ResponseEntity.notFound().build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> deleteCategoria(@PathVariable Long id) {
        if (categoriaRepository.existsById(id)) {
            categoriaRepository.deleteById(id);
            return ResponseEntity.ok("Categoría eliminada exitosamente!");
        }
        return ResponseEntity.notFound().build();
    }
}
