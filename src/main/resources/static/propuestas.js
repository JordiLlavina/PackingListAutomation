// La bandeja de propuestas de la IA y el detalle de una propuesta.
//
// En la bandeja: mientras hay alguna entrada leyéndose se pregunta cada pocos
// segundos cómo va y, cuando cambia algo, la página se recarga sola (sondeo,
// sin WebSockets, como el resto del programa).
//
// En el detalle: el formulario lo pone el tipo de la propuesta y no es un
// <form>; aquí se recogen sus casillas por los atributos data- y se mandan
// como JSON al aceptar. El servidor las monta sobre los datos guardados, así
// que lo que no tiene casilla no se pierde.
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

    // El PDF, al lado del formulario. Su dirección no se puede poner de src:
    // toda la aplicación responde con X-Frame-Options: DENY. Se pide por fetch
    // y se enseña desde una URL local del navegador. Si algo falla, el enlace
    // de encima lo sigue abriendo en otra pestaña.
    document.querySelectorAll('iframe[data-pdf]').forEach(function (visor) {
        fetch(visor.dataset.pdf)
            .then(function (respuesta) { return respuesta.ok ? respuesta.blob() : null; })
            .then(function (pdf) {
                if (pdf && pdf.type === 'application/pdf') {
                    visor.src = URL.createObjectURL(pdf);
                    visor.hidden = false;
                }
            })
            .catch(function () { /* se queda el enlace */ });
    });

    var formulario = document.getElementById('formularioPropuesta');

    function valorDe(casilla) {
        if (casilla.type === 'checkbox') {
            return casilla.checked;
        }
        if (casilla.hasAttribute('data-numero')) {
            return casilla.value.trim() === '' ? null : Number(casilla.value);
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

    // El motivo de la recarga anterior, si la hubo.
    try {
        var pendienteDeDecir = sessionStorage.getItem(AVISO_AL_RECARGAR);
        if (pendienteDeDecir) {
            sessionStorage.removeItem(AVISO_AL_RECARGAR);
            decirError(pendienteDeDecir + ' Revísala: se ha vuelto a cargar con lo que hay ahora.');
        }
    } catch (e) { /* nada que decir */ }

    // Las imágenes entre las que elegir las fotos: se piden al cargar, aparte,
    // porque sacarlas de un PDF tarda y no debe frenar la página.
    var zonaFotos = document.getElementById('fotosCandidatas');
    if (zonaFotos) {
        fetch(zonaFotos.dataset.url, { headers: { Accept: 'application/json' } })
            .then(function (respuesta) { return respuesta.ok ? respuesta.json() : []; })
            .then(function (candidatas) {
                if (!candidatas.length) {
                    return;
                }
                var lista = document.getElementById('listaCandidatas');
                candidatas.forEach(function (candidata) {
                    var etiqueta = document.createElement('label');
                    etiqueta.className = 'candidata';
                    var marca = document.createElement('input');
                    marca.type = 'checkbox';
                    marca.value = candidata.clave;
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
                    lista.appendChild(etiqueta);
                });
                zonaFotos.hidden = false;
            })
            .catch(function () { /* sin fotos que ofrecer: la propuesta se acepta igual */ });
    }
})();
