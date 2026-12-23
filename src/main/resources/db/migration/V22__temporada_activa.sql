-- Una temporada se puede dejar inactiva desde /temporadas (decisión del
-- usuario, diciembre de 2026): deja de salir en los desplegables de
-- temporada del programa, y los modelos que solo van en temporadas inactivas
-- dejan de salir en el catálogo y en la app de modelos (el catálogo los
-- enseña con «Mostrar temporadas inactivas»). No se borra nada y se puede
-- reactivar.
--
-- Todas las que ya existen siguen activas. SQL del subconjunto común a H2 y
-- PostgreSQL, como desde la V4.

alter table temporada_guardada add column activa boolean default true not null;
