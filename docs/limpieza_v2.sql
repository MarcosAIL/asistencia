-- =====================================================================================
-- Limpieza de restos de versiones anteriores (Sistema de Control de Asistencia v2)
--
-- Quita lo que el sistema ya no usa desde la versión 2:
--   * tabla categorias (las categorías laborales se reemplazaron por el área de trabajo)
--   * columna usuarios.categoria_id (y su clave foránea)
--   * columna usuarios.intentos_fallidos (el bloqueo de login ahora es por equipo y vive en memoria)
--   * privilegios LEER_CATEGORIAS y EDITAR_CATEGORIAS (y su asignación a roles)
--
-- No es obligatorio: el sistema funciona igual con estos restos. Sirve para dejar la base ordenada.
--
-- CÓMO EJECUTARLO (lo hace una persona, nunca un proceso automático):
--   1. Genere y DESCARGUE un respaldo: panel › Seguridad › Respaldos › Generar respaldo ahora › Descargar.
--   2. En phpMyAdmin, entre a la base del sistema (asistencia_db o la de producción).
--   3. Pestaña SQL › pegue todo este archivo › Continuar.
--   4. Revise el resultado de las consultas del final (deben volver vacías o en 0).
--   5. No hace falta reiniciar la aplicación: Hibernate no vuelve a crear lo que se quitó.
--
-- Se puede ejecutar más de una vez: si algo ya no existe, ese paso no hace nada.
-- =====================================================================================

-- 1. Clave foránea de usuarios.categoria_id (su nombre lo generó Hibernate; se busca en esta base)
SET @fk := (SELECT CONSTRAINT_NAME FROM information_schema.KEY_COLUMN_USAGE
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'usuarios'
              AND COLUMN_NAME = 'categoria_id' AND REFERENCED_TABLE_NAME IS NOT NULL LIMIT 1);
SET @sql := IF(@fk IS NULL, 'SELECT ''sin clave foránea de categoria_id'' AS paso_1',
               CONCAT('ALTER TABLE usuarios DROP FOREIGN KEY `', @fk, '`'));
PREPARE paso FROM @sql; EXECUTE paso; DEALLOCATE PREPARE paso;

-- 2. Columna usuarios.categoria_id
SET @sql := IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
                AND TABLE_NAME = 'usuarios' AND COLUMN_NAME = 'categoria_id') = 0,
               'SELECT ''categoria_id ya no existe'' AS paso_2',
               'ALTER TABLE usuarios DROP COLUMN categoria_id');
PREPARE paso FROM @sql; EXECUTE paso; DEALLOCATE PREPARE paso;

-- 3. Columna usuarios.intentos_fallidos
SET @sql := IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
                AND TABLE_NAME = 'usuarios' AND COLUMN_NAME = 'intentos_fallidos') = 0,
               'SELECT ''intentos_fallidos ya no existe'' AS paso_3',
               'ALTER TABLE usuarios DROP COLUMN intentos_fallidos');
PREPARE paso FROM @sql; EXECUTE paso; DEALLOCATE PREPARE paso;

-- 4. Tabla categorias
DROP TABLE IF EXISTS categorias;

-- 5. Privilegios de categorías (primero su asignación a roles)
DELETE rp FROM rol_privilegios rp
  JOIN privilegios p ON p.id = rp.privilegio_id
 WHERE p.nombre IN ('LEER_CATEGORIAS', 'EDITAR_CATEGORIAS');
DELETE FROM privilegios WHERE nombre IN ('LEER_CATEGORIAS', 'EDITAR_CATEGORIAS');

-- 6. Comprobación: ambas consultas deben devolver 0
SELECT COUNT(*) AS restos_en_usuarios FROM information_schema.COLUMNS
 WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'usuarios'
   AND COLUMN_NAME IN ('categoria_id', 'intentos_fallidos');
SELECT COUNT(*) AS restos_de_categorias FROM information_schema.TABLES
 WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'categorias';
