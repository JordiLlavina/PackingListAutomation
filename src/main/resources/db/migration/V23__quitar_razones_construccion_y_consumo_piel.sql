-- «Construcción» y «Consumo piel» dejan de ser razones de un cambio
-- (decisión del usuario, diciembre de 2026: no importa perder ese dato).
--
-- tipo_cambio es una lista separada por comas (V8). Las dos claves se quitan
-- de lo guardado y, si no queda ninguna otra, la modificación pasa a OTROS.
-- Sin esto las viejas se seguirían viendo, pero con la clave cruda, y corregir
-- uno de esos avisos desde la tablet daría un 400 (la clave ya no está en el yml).
--
-- Subconjunto común a H2 y PostgreSQL, como desde la V4.

update modificacion
set tipo_cambio = trim(both ',' from replace(replace(',' || tipo_cambio || ',', ',CONSTRUCCION,', ','), ',CONSUMO_PIEL,', ','))
where tipo_cambio like '%CONSTRUCCION%' or tipo_cambio like '%CONSUMO_PIEL%';

update modificacion set tipo_cambio = 'OTROS' where tipo_cambio = '';
