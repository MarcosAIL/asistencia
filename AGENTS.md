### Modificaciones de Base de Datos
- **Nunca ejecutes comandos de eliminación o destrucción estructural en la base de datos** (por ejemplo, `DROP COLUMN`, `ALTER TABLE ... DROP`, etc.) mediante terminal o scripts automáticos.
- Cuando haya cambios estructurales destructivos en los modelos de Spring Boot, notifícalo al usuario y **pídele que elimine la base de datos manualmente** desde su gestor (ej. phpMyAdmin).
- Espera a que el usuario confirme que ha eliminado y creado de nuevo la base de datos vacía antes de reiniciar Spring Boot para que Hibernate la recree automáticamente.