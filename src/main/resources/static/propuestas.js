// La bandeja de propuestas de la IA y el detalle de una propuesta.
//
// En la bandeja: mientras hay alguna entrada leyéndose se pregunta cada pocos
// segundos cómo va y, cuando cambia algo, la página se recarga sola (sondeo,
// sin WebSockets, como el resto del programa).
//
// En el detalle: el formulario lo pone el tipo de la propuesta y no es un
// <form>; aquí se recogen sus casillas por los atributos data- y se mandan
// como JSON al aceptar. El servidor las monta sobre los datos guardados, así
// que lo que no tiene casilla no se pierde. El de un prototipo o un modelo
// nuevo tiene además los botones de la etapa y el desplegable de temporadas
// del cliente, donde se puede crear la que nombra la ficha. Y a cualquier
// propuesta pendiente se le pueden añadir la ficha técnica o fotos.
(function () {
    'use strict';

    // --- La bandeja ---

    var bandeja = document.getElementById('bandeja');
    if (bandeja && bandeja.dataset.leyendo) {
        var antes = bandeja.dataset.leyendo;
        var sondeo = setInterval(function () {
            fetch('/propuestas/estado', { headers: { Accept: 'application/json' } })
                .then(function (respuesta) { return respuesta.ok ? respuesta.json() : null; })
                .then(function (estado) {
                    if (estado && estado.leyendo.join(',') !== antes) {
                        clearInterval(sondeo);
                        window.location.reload();
                    }
                })
                .catch(function () { /* se vuelve a preguntar en la siguiente vuelta */ });
        }, 4000);
    }

    // --- El detalle ---

    var formulario = document.getElementById('formularioPropuesta');

    function valorDe(casilla) {
        if (casilla.type === 'checkbox') {
            return casilla.checked;
        }
        if (casilla.hasAttribute('data-numero')) {
            var numero = casilla.value.trim() === '' ? NaN : Number(casilla.value);
            return isNaN(numero) ? null : numero;
        }
        return casilla.value;
    }

    /** Lo tecleado en el formulario del tipo, como el objeto que espera el servidor. */
    function recoger() {
        var datos = {};
        if (!formulario) {
            return datos;
        }
        formulario.querySelectorAll('[data-campo]').forEach(function (casilla) {
            datos[casilla.dataset.campo] = valorDe(casilla);
        });
        formulario.querySelectorAll('[data-grupo]').forEach(function (grupo) {
            var objeto = {};
            grupo.querySelectorAll('[data-subcampo]').forEach(function (casilla) {
                objeto[casilla.dataset.subcampo] = valorDe(casilla);
            });
            datos[grupo.dataset.grupo] = objeto;
        });
        formulario.querySelectorAll('[data-lista]').forEach(function (lista) {
            var filas = [];
            lista.querySelectorAll('[data-fila]').forEach(function (fila) {
                var objeto = {};
                var conAlgo = false;
                fila.querySelectorAll('[data-subcampo]').forEach(function (casilla) {
                    objeto[casilla.dataset.subcampo] = valorDe(casilla);
                    conAlgo = conAlgo || String(casilla.value).trim() !== '';
                });
                if (conAlgo) {
                    filas.push(objeto);
                }
            });
            datos[lista.dataset.lista] = filas;
        });
        var marcas = {};
        formulario.querySelectorAll('[data-marcas]').forEach(function (casilla) {
            marcas[casilla.dataset.marcas] = marcas[casilla.dataset.marcas] || [];
            if (casilla.checked) {
                marcas[casilla.dataset.marcas].push(casilla.value);
            }
        });
        Object.keys(marcas).forEach(function (nombre) { datos[nombre] = marcas[nombre]; });
        return datos;
    }

    // «Es CONCERIA TOSCANA»: pone ese valor en su casilla.
    document.querySelectorAll('[data-poner]').forEach(function (boton) {
        boton.addEventListener('click', function () {
            var casilla = formulario && formulario.querySelector('[data-campo="' + boton.dataset.poner + '"]');
            if (casilla) {
                casilla.value = boton.dataset.valor;
                casilla.focus();
            }
        });
    });

    // --- El formulario de un prototipo o de un modelo nuevo (propuestas-modelo.html) ---

    // La etapa: tres botones y solo uno elegido; el valor va en una casilla oculta.
    var etapa = document.getElementById('etapaModelo');
    document.querySelectorAll('button[data-etapa]').forEach(function (boton) {
        boton.addEventListener('click', function () {
            etapa.value = boton.value;
            document.querySelectorAll('button[data-etapa]').forEach(function (otro) {
                var elegido = otro === boton;
                otro.classList.toggle('activo', elegido);
                otro.setAttribute('aria-checked', String(elegido));
            });
        });
    });

    var cliente = document.getElementById('clienteModelo');
    var temporada = document.getElementById('temporadaModelo');
    if (cliente && temporada) {
        var NUEVA = 'nueva';
        var campo = document.getElementById('campoTemporada');
        var leida = (campo.dataset.leida || '').trim();
        var zonaNueva = document.getElementById('nuevaTemporada');
        var nombreNueva = document.getElementById('nombreTemporadaNueva');
        var crearNueva = document.getElementById('crearTemporadaNueva');
        var crearLeida = document.getElementById('crearTemporadaLeida');
        var notaLeida = document.getElementById('temporadaLeida');
        var errorTemporada = document.getElementById('errorTemporada');
        var desactivado = temporada.closest('fieldset') && temporada.closest('fieldset').disabled;

        // Todas las temporadas, de todos los clientes; el desplegable enseña las del elegido.
        var todas = [];
        temporada.querySelectorAll('option[data-cliente]').forEach(function (opcion) {
            todas.push({ id: opcion.value, cliente: opcion.dataset.cliente, temporada: opcion.textContent });
        });

        var compacto = function (texto) { return String(texto).replace(/\s+/g, '').toUpperCase(); };
        var delCliente = function () {
            return todas.filter(function (t) { return t.cliente === cliente.value; });
        };

        var decirTemporada = function (texto) {
            errorTemporada.textContent = texto || '';
            errorTemporada.hidden = !texto;
        };

        /** Rehace el desplegable con las del cliente, conservando la elegida si sigue siendo suya. */
        var pintar = function (elegida) {
            var suyas = delCliente();
            temporada.textContent = '';
            var vacia = document.createElement('option');
            vacia.value = '';
            vacia.textContent = !cliente.value ? 'Elige antes el cliente'
                : suyas.length === 0 ? 'Este cliente no tiene temporadas guardadas' : 'Elige la temporada';
            temporada.appendChild(vacia);
            suyas.forEach(function (t) {
                var opcion = document.createElement('option');
                opcion.value = t.id;
                opcion.textContent = t.temporada;
                temporada.appendChild(opcion);
            });
            if (cliente.value) {
                var nueva = document.createElement('option');
                nueva.value = NUEVA;
                nueva.textContent = 'Nueva temporada…';
                temporada.appendChild(nueva);
            }
            temporada.value = suyas.some(function (t) { return t.id === elegida; }) ? elegida : '';
            temporada.disabled = desactivado || !cliente.value;
            actualizar();
        };

        /** El botón de crear la que nombra la ficha y la nota de lo leído, según lo elegido. */
        var actualizar = function () {
            var sinElegir = temporada.value === '';
            var porCrear = sinElegir && cliente.value && leida
                && !delCliente().some(function (t) { return compacto(t.temporada) === compacto(leida); });
            crearLeida.hidden = desactivado || !porCrear;
            if (porCrear) {
                var nombreCliente = cliente.options[cliente.selectedIndex].textContent;
                crearLeida.textContent = '+ Crear la temporada «' + leida + '» de ' + nombreCliente;
            }
            notaLeida.hidden = !(sinElegir && leida);
            zonaNueva.hidden = temporada.value !== NUEVA;
        };

        var crear = function (nombre) {
            var limpio = (nombre || '').trim();
            if (!limpio || !cliente.value) {
                return;
            }
            crearNueva.disabled = true;
            crearLeida.disabled = true;
            decirTemporada('');
            fetch('/propuestas/temporadas', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
                body: JSON.stringify({ cliente: cliente.value, temporada: limpio })
            }).then(function (respuesta) {
                return respuesta.json().catch(function () { return {}; }).then(function (json) {
                    if (!respuesta.ok) {
                        throw new Error(json.mensaje || 'No se ha podido crear la temporada.');
                    }
                    return json;
                });
            }).then(function (creada) {
                todas.push({ id: String(creada.id), cliente: creada.cliente, temporada: creada.temporada });
                pintar(String(creada.id));
            }).catch(function (fallo) {
                decirTemporada(fallo.message);
                refrescar();
            }).then(function () {
                crearNueva.disabled = false;
                crearLeida.disabled = false;
            });
        };

        // Las del cliente se vuelven a pedir al elegirlo y al volver a esta pestaña: quien la crea en
        // /temporadas (el lápiz la abre en otra) la ve aquí sin recargar.
        var refrescar = function () {
            var elCliente = cliente.value;
            if (!elCliente || desactivado) {
                return;
            }
            fetch('/propuestas/temporadas?cliente=' + encodeURIComponent(elCliente),
                { headers: { Accept: 'application/json' } })
                .then(function (respuesta) { return respuesta.ok ? respuesta.json() : null; })
                .then(function (suyas) {
                    if (!suyas || cliente.value !== elCliente) {
                        return;
                    }
                    var elegida = temporada.value;
                    todas = todas.filter(function (t) { return t.cliente !== elCliente; }).concat(suyas.map(
                        function (t) { return { id: String(t.id), cliente: t.cliente, temporada: t.temporada }; }));
                    if (elegida !== NUEVA) {
                        pintar(elegida);
                    }
                })
                .catch(function () { /* se queda la lista que había */ });
        };

        cliente.addEventListener('change', function () {
            decirTemporada('');
            pintar('');
            refrescar();
        });
        temporada.addEventListener('change', function () {
            decirTemporada('');
            if (temporada.value === NUEVA) {
                nombreNueva.value = leida;
                nombreNueva.focus();
            }
            actualizar();
        });
        crearNueva.addEventListener('click', function () { crear(nombreNueva.value); });
        nombreNueva.addEventListener('keydown', function (evento) {
            if (evento.key === 'Enter') {
                evento.preventDefault();
                crear(nombreNueva.value);
            }
        });
        crearLeida.addEventListener('click', function () { crear(leida); });
        window.addEventListener('focus', refrescar);
        pintar(temporada.value);
    }

    var AVISO_AL_RECARGAR = 'propuestas.avisoAlRecargar';
    var aceptar = document.getElementById('aceptarPropuesta');
    var error = document.getElementById('errorAceptar');

    function decirError(texto) {
        if (error) {
            error.textContent = texto;
            error.hidden = !texto;
        }
    }

    if (aceptar) {
        aceptar.addEventListener('click', function () {
            var fotos = [];
            document.querySelectorAll('#listaCandidatas input[type="checkbox"]:checked').forEach(function (marca) {
                fotos.push(marca.value);
            });
            aceptar.disabled = true;
            decirError('');
            fetch(aceptar.dataset.url, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
                body: JSON.stringify({ datos: recoger(), fotos: fotos })
            }).then(function (respuesta) {
                return respuesta.json().catch(function () { return {}; }).then(function (json) {
                    if (!respuesta.ok || !json.ok) {
                        var fallo = new Error(json.mensaje || 'No se ha podido aceptar: vuelve a intentarlo.');
                        fallo.recargar = json.recargar === true;
                        throw fallo;
                    }
                    return json;
                });
            }).then(function () {
                // Vuelve a esta misma propuesta, que ya enseña «Aceptada» y el enlace a lo creado.
                window.location.reload();
            }).catch(function (fallo) {
                if (fallo.recargar) {
                    // Lo que hay ha cambiado (esa piel ya existe, alguien la aceptó en otra pestaña): el
                    // servidor ha guardado lo tecleado y la página se recarga para enseñarla como ha quedado.
                    try {
                        sessionStorage.setItem(AVISO_AL_RECARGAR, fallo.message);
                    } catch (e) { /* sin sessionStorage se recarga igual, sin la frase */ }
                    window.location.reload();
                    return;
                }
                aceptar.disabled = false;
                decirError(fallo.message);
            });
        });
    }

    // Añadir la ficha técnica o fotos a mano: se suben al elegirlas y la página
    // se recarga para enseñarlas en los documentos y entre las fotos. Con ellas
    // va lo tecleado en el formulario, que el servidor guarda antes: subir una
    // foto no borra lo corregido.
    var subir = document.getElementById('subirDocumentos');
    var estadoSubida = document.getElementById('estadoSubida');
    if (subir) {
        var decirSubida = function (texto, esError) {
            estadoSubida.textContent = texto || '';
            estadoSubida.hidden = !texto;
            estadoSubida.classList.toggle('error-subida', !!esError);
        };
        subir.addEventListener('change', function () {
            if (!subir.files || !subir.files.length) {
                return;
            }
            var cuerpo = new FormData();
            Array.prototype.forEach.call(subir.files, function (fichero) { cuerpo.append('ficheros', fichero); });
            cuerpo.append('datos', JSON.stringify(recoger()));
            subir.disabled = true;
            decirSubida(subir.files.length > 1 ? 'Subiendo ' + subir.files.length + ' archivos…' : 'Subiendo…');
            fetch(subir.dataset.url, { method: 'POST', headers: { Accept: 'application/json' }, body: cuerpo })
                .then(function (respuesta) {
                    return respuesta.json().catch(function () { return {}; }).then(function (json) {
                        if (!respuesta.ok || !json.ok) {
                            throw new Error(json.mensaje || 'No se ha podido subir: vuelve a intentarlo.');
                        }
                    });
                })
                .then(function () { window.location.reload(); })
                .catch(function (fallo) {
                    subir.disabled = false;
                    subir.value = '';
                    decirSubida(fallo.message, true);
                });
        });
    }

    // El motivo de la recarga anterior, si la hubo.
    try {
        var pendienteDeDecir = sessionStorage.getItem(AVISO_AL_RECARGAR);
        if (pendienteDeDecir) {
            sessionStorage.removeItem(AVISO_AL_RECARGAR);
            decirError(pendienteDeDecir + ' Revísala: se ha vuelto a cargar con lo que hay ahora.');
        }
    } catch (e) { /* nada que decir */ }

    // --- Las fotos ---
    //
    // Entre las fotos salen las imágenes adjuntas (se piden al cargar, sin
    // abrir ningún PDF, y llegan sin marcar) y las que se eligen de cada PDF
    // con «Elegir sus fotos», en su emergente, como en la carga en batería
    // (llegan ya marcadas). Lo marcado es lo que se manda al aceptar.
    var zonaFotos = document.getElementById('fotosCandidatas');
    if (zonaFotos) {
        var lista = document.getElementById('listaCandidatas');
        var botonesPdf = document.querySelectorAll('button.elegir-fotos-pdf');
        var adjuntas = [];
        /** Por documento, sus candidatas: se sacan la primera vez que se abre su emergente y valen media hora. */
        var delPdf = {};
        /** Por documento, las elegidas en su emergente, en el orden del PDF. */
        var elegidasPdf = {};
        /** Las claves marcadas, de las adjuntas y de los PDF. */
        var marcadas = {};

        var candidataEn = function (candidata, conMarca) {
            var etiqueta = document.createElement('label');
            etiqueta.className = 'candidata';
            var marca = document.createElement('input');
            marca.type = 'checkbox';
            marca.value = candidata.clave;
            marca.checked = !!conMarca;
            var imagen = document.createElement('img');
            imagen.src = candidata.url;
            imagen.alt = candidata.origen;
            imagen.loading = 'lazy';
            var pie = document.createElement('span');
            pie.className = 'candidata-pie';
            pie.textContent = candidata.origen + ' · ' + candidata.ancho + '×' + candidata.alto;
            etiqueta.appendChild(marca);
            etiqueta.appendChild(imagen);
            etiqueta.appendChild(pie);
            return etiqueta;
        };

        var pintarFotos = function () {
            lista.textContent = '';
            var todas = adjuntas.slice();
            botonesPdf.forEach(function (boton) {
                var suyas = elegidasPdf[boton.dataset.documento] || [];
                todas = todas.concat(suyas);
                var cuantas = suyas.filter(function (c) { return marcadas[c.clave]; }).length;
                boton.textContent = cuantas ? 'Cambiar sus fotos (' + cuantas + ')' : 'Elegir sus fotos';
            });
            todas.forEach(function (candidata) {
                var etiqueta = candidataEn(candidata, marcadas[candidata.clave]);
                etiqueta.querySelector('input').addEventListener('change', function (evento) {
                    if (evento.target.checked) {
                        marcadas[candidata.clave] = true;
                    } else {
                        delete marcadas[candidata.clave];
                    }
                    pintarFotos();
                });
                lista.appendChild(etiqueta);
            });
            zonaFotos.hidden = todas.length === 0;
        };

        fetch(zonaFotos.dataset.url + '?adjuntas=true', { headers: { Accept: 'application/json' } })
            .then(function (respuesta) { return respuesta.ok ? respuesta.json() : []; })
            .then(function (candidatas) {
                adjuntas = candidatas;
                pintarFotos();
            })
            .catch(function () { /* sin fotos que ofrecer: la propuesta se acepta igual */ });

        var dialogoFicha = document.getElementById('dialogoFicha');
        var rejilla = document.getElementById('candidatasFicha');
        var aceptarFicha = document.getElementById('aceptarFicha');
        var fichaAbierta = null;

        var ponerEnRejilla = function (candidatas) {
            rejilla.textContent = '';
            if (!candidatas.length) {
                var nada = document.createElement('p');
                nada.className = 'ayuda';
                nada.textContent = 'Este PDF no tiene ninguna imagen que se pueda usar.';
                rejilla.appendChild(nada);
                return;
            }
            candidatas.forEach(function (candidata) {
                rejilla.appendChild(candidataEn(candidata, marcadas[candidata.clave]));
            });
            aceptarFicha.disabled = false;
        };

        botonesPdf.forEach(function (boton) {
            boton.addEventListener('click', function () {
                var documento = boton.dataset.documento;
                fichaAbierta = null;
                aceptarFicha.disabled = true;
                document.getElementById('tituloFicha').textContent = 'Imágenes de ' + boton.dataset.nombre;
                rejilla.textContent = '';
                var sacando = document.createElement('p');
                sacando.className = 'ayuda';
                sacando.textContent = 'Sacando las imágenes del PDF…';
                rejilla.appendChild(sacando);
                dialogoFicha.showModal();
                var yaSacadas = delPdf[documento];
                var pedidas = yaSacadas ? Promise.resolve(yaSacadas)
                    : fetch(zonaFotos.dataset.url + '?documento=' + encodeURIComponent(documento),
                        { headers: { Accept: 'application/json' } })
                        .then(function (respuesta) {
                            if (!respuesta.ok) {
                                throw new Error('No se han podido sacar las imágenes del PDF: vuelve a intentarlo.');
                            }
                            return respuesta.json();
                        });
                pedidas.then(function (candidatas) {
                    delPdf[documento] = candidatas;
                    fichaAbierta = documento;
                    ponerEnRejilla(candidatas);
                }).catch(function (fallo) {
                    rejilla.textContent = '';
                    var aviso = document.createElement('p');
                    aviso.className = 'alerta error';
                    aviso.textContent = fallo.message;
                    rejilla.appendChild(aviso);
                });
            });
        });

        document.getElementById('cancelarFicha').addEventListener('click', function () { dialogoFicha.close(); });
        aceptarFicha.addEventListener('click', function () {
            if (fichaAbierta === null) {
                return;
            }
            var suyas = delPdf[fichaAbierta] || [];
            var elegidas = {};
            rejilla.querySelectorAll('input[type="checkbox"]:checked').forEach(function (casilla) {
                elegidas[casilla.value] = true;
            });
            suyas.forEach(function (candidata) {
                if (elegidas[candidata.clave]) {
                    marcadas[candidata.clave] = true;
                } else {
                    delete marcadas[candidata.clave];
                }
            });
            elegidasPdf[fichaAbierta] = suyas.filter(function (candidata) { return elegidas[candidata.clave]; });
            dialogoFicha.close();
            pintarFotos();
        });
    }
})();
