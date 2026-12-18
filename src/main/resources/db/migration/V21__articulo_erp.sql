-- Catálogo de artículos del ERP (ICSUITE) para autocompletar los códigos en
-- la pantalla de expediciones (/expediciones).
--
-- Se llena subiendo el excel de artículos que exporta ICSUITE (CODI,
-- DENOMINACIO) desde /expediciones/articulos, y se completa solo con lo que
-- contesta el programa de expediciones cuando un código no estaba (origen
-- ERP, con la descripción recortada por él a unos 35 caracteres). La del
-- excel manda: al reimportar pisa la del ERP, nunca al revés.
--
-- No mueve datos. SQL del subconjunto común a H2 y PostgreSQL, como desde la V4.

create table articulo_erp (
    codigo varchar(40) not null,
    denominacion varchar(200),
    origen varchar(10) not null,          -- EXCEL o ERP
    actualizado timestamp(6) not null,
    primary key (codigo)
);
