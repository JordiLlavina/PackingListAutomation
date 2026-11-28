// Los ajustes de la IA de las propuestas: elegir el modelo de cada lectura,
// ver el texto que recibe la IA y probar varios modelos con la misma entrada.
(function () {
    'use strict';

    function elemento(etiqueta, clase, texto) {
        var nuevo = document.createElement(etiqueta);
        if (clase) {
            nuevo.className = clase;
        }
        if (texto !== undefined && texto !== null) {
            nuevo.textContent = texto;
        }
        return nuevo;
    }

    function leerJson(respuesta) {
        return respuesta.json().catch(function () { return {}; }).then(function (json) {
            if (!respuesta.ok || json.ok === false) {
                throw new Error(json.mensaje || 'No se ha podido hacer: vuelve a intentarlo.');
            }
            return json;
        });
    }

    // --- El modelo de cada lectura: se guarda al elegirlo ---

    document.querySelectorAll('select.modelo-de-lectura').forEach(function (desplegable) {
        var guardado = desplegable.value;
        var estado = desplegable.parentElement.querySelector('.estado-celda');
        desplegable.addEventListener('change', function () {
            estado.textContent = 'Guardando…';
            estado.className = 'estado-celda';
            fetch(desplegable.dataset.url, {
                method: 'POST',
                body: new URLSearchParams({ clave: desplegable.dataset.clave, modelo: desplegable.value })
            }).then(leerJson).then(function () {
                // Se recarga para que el coste de la fila sea el del modelo recién elegido.
                window.location.reload();
            }).catch(function (fallo) {
                // Un desplegable vuelve a lo guardado: se quedaría enseñando algo que no es verdad.
                desplegable.value = guardado;
                estado.textContent = fallo.message;
                estado.className = 'estado-celda error';
            });
        });
    });

    // --- La ventana con el texto que recibe la IA ---

    var dialogo = document.getElementById('dialogoInstrucciones');
    var texto = document.getElementById('textoInstrucciones');

    document.querySelectorAll('[data-instrucciones]').forEach(function (boton) {
        boton.addEventListener('click', function () {
            fetch(boton.dataset.instrucciones, { headers: { Accept: 'application/json' } })
                .then(leerJson)
                .then(function (json) {
                    document.getElementById('tituloInstrucciones').textContent = json.titulo;
                    texto.textContent = '';
                    json.secciones.forEach(function (seccion) {
                        var cuerpo = elemento('pre', 'texto-instrucciones', seccion.texto);
                        if (seccion.plegada) {
                            var plegable = elemento('details', 'seccion-instrucciones');
                            plegable.appendChild(elemento('summary', null, seccion.titulo));
                            plegable.appendChild(cuerpo);
                            texto.appendChild(plegable);
                        } else {
                            texto.appendChild(elemento('h4', 'subtitulo-ficha', seccion.titulo));
                            texto.appendChild(cuerpo);
                        }
                    });
                    dialogo.showModal();
                    texto.scrollTop = 0;
                })
                .catch(function (fallo) { window.alert(fallo.message); });
        });
    });
    if (dialogo) {
        document.getElementById('cerrarInstrucciones').addEventListener('click', function () { dialogo.close(); });
    }

    // --- La prueba de modelos ---

    var prueba = document.getElementById('pruebaModelos');
    var formulario = document.getElementById('formPrueba');
    if (!prueba || !formulario) {
        return;
    }
    var error = document.getElementById('errorPrueba');
    var espera = document.getElementById('esperaPrueba');
    var resultado = document.getElementById('resultadoPrueba');
    var lanzar = document.getElementById('lanzarPrueba');

    function decirError(mensaje) {
        error.textContent = mensaje;
        error.hidden = !mensaje;
    }

    /** Una columna por modelo: lo que tardó y costó, y debajo cada campo, con las diferencias marcadas. */
    function pintar(datos) {
        resultado.textContent = '';
        var tabla = elemento('table', 'tabla-prueba-modelos');
        var cabecera = elemento('tr');
        cabecera.appendChild(elemento('th', null, ''));
        datos.columnas.forEach(function (columna) {
            var celda = elemento('th', null, columna.nombre);
            celda.appendChild(elemento('span', 'medida-prueba', columna.error ? 'Ha fallado'
                : columna.pendiente ? 'Leyendo…' : columna.medida));
            cabecera.appendChild(celda);
        });
        var cabeza = elemento('thead');
        cabeza.appendChild(cabecera);
        tabla.appendChild(cabeza);
        var cuerpo = elemento('tbody');
        if (datos.columnas.some(function (columna) { return columna.error; })) {
            var filaError = elemento('tr');
            filaError.appendChild(elemento('th', null, 'Error'));
            datos.columnas.forEach(function (columna) {
                filaError.appendChild(elemento('td', columna.error ? 'error-prueba' : null, columna.error || ''));
            });
            cuerpo.appendChild(filaError);
        }
        datos.filas.forEach(function (fila) {
            var linea = elemento('tr', fila.distinto ? 'distinto' : null);
            linea.appendChild(elemento('th', null, fila.campo));
            fila.valores.forEach(function (valor) { linea.appendChild(elemento('td', null, valor)); });
            cuerpo.appendChild(linea);
        });
        tabla.appendChild(cuerpo);
        var envoltorio = elemento('div', 'scroll-tabla');
        envoltorio.appendChild(tabla);
        resultado.appendChild(envoltorio);
        if (datos.terminada) {
            var distintos = datos.filas.filter(function (fila) { return fila.distinto; }).length;
            resultado.insertBefore(elemento('p', 'ayuda', distintos === 0
                ? 'Los modelos han sacado lo mismo.'
                : 'En amarillo, ' + (distintos === 1 ? 'el campo en el que' : 'los ' + distintos + ' campos en los que')
                    + ' los modelos no coinciden.'), envoltorio);
        }
    }

    function seguir(pruebaId) {
        fetch(prueba.dataset.url + '/' + pruebaId, { headers: { Accept: 'application/json' } })
            .then(leerJson)
            .then(function (datos) {
                pintar(datos);
                if (datos.terminada) {
                    espera.hidden = true;
                    lanzar.disabled = false;
                } else {
                    setTimeout(function () { seguir(pruebaId); }, 2000);
                }
            })
            .catch(function (fallo) {
                espera.hidden = true;
                lanzar.disabled = false;
                decirError(fallo.message);
            });
    }

    formulario.addEventListener('submit', function (evento) {
        evento.preventDefault();
        var datos = new URLSearchParams(new FormData(formulario));
        var marcados = formulario.querySelectorAll('input[name="modelos"]:checked').length;
        if (marcados === 0) {
            decirError('Marca al menos un modelo.');
            return;
        }
        decirError('');
        fetch(prueba.dataset.url + '/estimar', { method: 'POST', body: datos })
            .then(leerJson)
            .then(function (estimacion) {
                if (!window.confirm('Vas a hacer ' + marcados + (marcados === 1 ? ' llamada' : ' llamadas')
                        + ' de pago a la IA' + (estimacion.texto ? ' (' + estimacion.texto + ')' : '') + '. ¿Seguir?')) {
                    return null;
                }
                lanzar.disabled = true;
                espera.hidden = false;
                resultado.textContent = '';
                return fetch(prueba.dataset.url, { method: 'POST', body: datos }).then(leerJson);
            })
            .then(function (lanzada) {
                if (lanzada) {
                    seguir(lanzada.pruebaId);
                }
            })
            .catch(function (fallo) {
                espera.hidden = true;
                lanzar.disabled = false;
                decirError(fallo.message);
            });
    });
})();
