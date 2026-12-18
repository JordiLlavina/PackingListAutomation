/*
 * Pantalla /expediciones: la entrega de material al ERP desde el móvil o el PC.
 *
 * Cuatro pasos (entrar, expedición, caja, artículos) sobre la API JSON de
 * /expediciones/api, que por detrás pulsa los botones del programa viejo del
 * ERP. Lo que se recuerda en el navegador (usuario, última expedición, tipos
 * de caja usados) es solo comodidad: sin localStorage todo funciona igual.
 *
 * Lo único delicado es «Añadir a la caja»: cada línea se graba en el ERP al
 * momento y no se puede borrar desde el programa. Por eso el botón se apaga
 * mientras se envía (contra el doble toque) y, si la respuesta no llega, no se
 * repite: se avisa y se abre «En cajas» para mirar si se grabó.
 */
(function () {
    "use strict";

    var raiz = document.getElementById("exp");
    var API = raiz.getAttribute("data-api");
    var MAX_SUGERENCIAS = 12;
    var MAX_RECIENTES = 5;

    var estado = null;          // el último Estado de la API
    var formularioCaja = null;  // el último FormularioCajaVista
    var tipoElegido = null;
    var material = [];          // MaterialExpedicion de la expedición abierta
    var ficha = null;           // el artículo consultado, pendiente de añadir
    var ocupado = false;

    // ----------------------------------------------------------- utilidades

    function $(id) { return document.getElementById(id); }

    function guardado(clave, valor) {
        try {
            if (valor === undefined) return localStorage.getItem("expediciones." + clave);
            localStorage.setItem("expediciones." + clave, valor);
        } catch (e) { /* navegación privada: sin recuerdos */ }
        return null;
    }

    function numero(valor) {
        if (valor === null || valor === undefined) return "";
        return Number(valor).toLocaleString("es-ES", { maximumFractionDigits: 3 });
    }

    function normalizar(texto) {
        return (texto || "").normalize("NFD").replace(/[\u0300-\u036f]/g, "").toUpperCase().trim();
    }

    function compacto(texto) {
        return normalizar(texto).replace(/[^A-Z0-9]/g, "");
    }

    function mensaje(texto, tipo) {
        var caja = $("exp-mensaje");
        if (!texto) {
            caja.hidden = true;
            return;
        }
        caja.className = "alerta exp-mensaje" + (tipo ? " " + tipo : "");
        caja.textContent = texto;
        caja.hidden = false;
        if (tipo === "error" || tipo === "aviso") caja.scrollIntoView({ block: "nearest" });
    }

    function api(metodo, ruta, cuerpo) {
        var opciones = { method: metodo, headers: { "Accept": "application/json" } };
        if (cuerpo !== undefined) {
            opciones.headers["Content-Type"] = "application/json";
            opciones.body = JSON.stringify(cuerpo);
        }
        return fetch(API + ruta, opciones).then(function (r) {
            return r.text().then(function (texto) {
                var datos = null;
                try { datos = texto ? JSON.parse(texto) : null; } catch (e) { datos = null; }
                if (!r.ok) {
                    var error = new Error(datos && datos.mensaje ? datos.mensaje : "Error " + r.status + " del servidor");
                    error.motivo = datos && datos.motivo ? datos.motivo : "SERVIDOR";
                    throw error;
                }
                return datos;
            });
        }, function () {
            var error = new Error("No se llega a este programa: revisa la conexión del móvil a la red.");
            error.motivo = "SIN_RED";
            throw error;
        });
    }

    /** Trata un error de la API: la sesión perdida vuelve a la pantalla de entrar. */
    function fallo(error) {
        if (error.motivo === "SESION") {
            estado = null;
            mostrarPaso("entrar");
            mensaje(error.message + ". Vuelve a entrar.", "error");
            return;
        }
        mensaje(error.message, "error");
    }

    function trabajando(boton, si) {
        ocupado = si;
        if (boton) {
            boton.disabled = si;
            if (si) {
                boton.dataset.texto = boton.textContent;
                boton.textContent = "Un momento…";
            } else if (boton.dataset.texto) {
                boton.textContent = boton.dataset.texto;
            }
        }
    }

    function mostrarPaso(paso) {
        ["entrar", "expedicion", "caja", "trabajo"].forEach(function (p) {
            $("paso-" + p).hidden = p !== paso;
        });
        if (paso === "entrar") {
            $("usuario").value = $("usuario").value || guardado("usuario") || "";
            ($("usuario").value ? $("password") : $("usuario")).focus();
        } else if (paso === "expedicion") {
            var ultima = guardado("ultima");
            var input = $("numero-expedicion");
            if (estado && estado.expedicion) input.value = estado.expedicion;
            else if (ultima && !input.value) input.value = ultima;
            $("ultima-expedicion").hidden = !ultima;
            $("ultima-expedicion").textContent = ultima ? "La última abierta en este dispositivo: " + ultima : "";
            input.focus();
            input.select();
        }
    }

    // ------------------------------------------------------------ arranque

    function arrancar() {
        api("GET", "/estado").then(function (e) {
            estado = e;
            if (!e.conectado) {
                mostrarPaso("entrar");
            } else if (e.caja) {
                irATrabajo();
            } else if (e.expedicion) {
                api("POST", "/caja/formulario").then(pintarCaja, fallo);
            } else {
                mostrarPaso("expedicion");
            }
        }, function (error) {
            mostrarPaso("entrar");
            fallo(error);
        });
    }

    // -------------------------------------------------------------- entrar

    $("form-entrar").addEventListener("submit", function (ev) {
        ev.preventDefault();
        if (ocupado) return;
        var boton = ev.submitter || this.querySelector("button");
        var usuario = $("usuario").value.trim();
        trabajando(boton, true);
        mensaje(null);
        api("POST", "/entrar", { usuario: usuario, password: $("password").value }).then(function (e) {
            estado = e;
            guardado("usuario", usuario);
            $("password").value = "";
            mostrarPaso("expedicion");
        }, fallo).finally(function () { trabajando(boton, false); });
    });

    function salir() {
        api("POST", "/salir").then(function (e) {
            estado = e;
            material = [];
            mensaje("Has salido del ERP.", "ok");
            mostrarPaso("entrar");
        }, fallo);
    }

    // ---------------------------------------------------------- expedición

    $("form-expedicion").addEventListener("submit", function (ev) {
        ev.preventDefault();
        if (ocupado) return;
        var boton = ev.submitter || this.querySelector("button");
        var numeroExp = parseInt($("numero-expedicion").value, 10);
        trabajando(boton, true);
        mensaje(null);
        api("POST", "/expedicion", { numero: numeroExp }).then(function (f) {
            guardado("ultima", String(numeroExp));
            material = [];
            pintarCaja(f);
        }, fallo).finally(function () { trabajando(boton, false); });
    });

    // ---------------------------------------------------------------- caja

    function recientes() {
        try { return JSON.parse(guardado("tiposRecientes") || "[]"); } catch (e) { return []; }
    }

    function pintarCaja(f) {
        formularioCaja = f;
        estado = f.estado;
        var abierta = estado.caja;
        $("caja-expedicion").textContent = "· expedición " + estado.expedicion;
        $("volver-trabajo").hidden = !abierta;

        var propuesta = f.cajaPropuesta || 1;
        var palet = f.paletPropuesto || (abierta ? abierta.palet : 1);
        $("numero-caja").value = abierta ? abierta.numero : propuesta;
        $("numero-palet").value = palet;

        // Atajos: la caja que propone el ERP (la última) y una nueva detrás de ella.
        var atajos = $("atajos-caja");
        atajos.innerHTML = "";
        var ultima = abierta ? Math.max(abierta.numero, propuesta) : propuesta;
        [[ultima, "Seguir en la " + ultima], [ultima + 1, "Caja nueva: " + (ultima + 1)]].forEach(function (a) {
            var b = document.createElement("button");
            b.type = "button";
            b.className = "mini";
            b.textContent = a[1];
            b.addEventListener("click", function () { $("numero-caja").value = a[0]; });
            atajos.appendChild(b);
        });

        tipoElegido = abierta ? abierta.tipo : f.tipoPropuesto;
        $("filtro-tipos").value = "";
        pintarTipos();
        mostrarPaso("caja");
        mensaje(null);
        var elegido = $("lista-tipos").querySelector(".elegido");
        if (elegido) elegido.scrollIntoView({ block: "nearest" });
    }

    function pintarTipos() {
        var filtro = normalizar($("filtro-tipos").value).replace(/[X×*,.]/g, " ").split(/\s+/).filter(Boolean);
        var lista = $("lista-tipos");
        lista.innerHTML = "";
        formularioCaja.tipos.forEach(function (t) {
            var nombre = normalizar(t.nombre).replace(/[X×*,.]/g, " ");
            var partes = nombre.split(/\s+/);
            var pasa = filtro.every(function (f) {
                return partes.some(function (p) { return p.indexOf(f) === 0; });
            });
            if (!pasa) return;
            lista.appendChild(botonTipo(t));
        });
        if (!lista.children.length) {
            var vacio = document.createElement("p");
            vacio.className = "ayuda";
            vacio.textContent = "Ningún tipo de caja con esas medidas.";
            lista.appendChild(vacio);
        }

        var zona = $("tipos-recientes");
        zona.innerHTML = "";
        var ids = recientes().filter(function (id) {
            return formularioCaja.tipos.some(function (t) { return t.id === id; });
        });
        zona.hidden = !ids.length || filtro.length > 0;
        if (ids.length) {
            var rotulo = document.createElement("span");
            rotulo.className = "exp-rotulo";
            rotulo.textContent = "Usadas aquí:";
            zona.appendChild(rotulo);
            ids.forEach(function (id) {
                var t = formularioCaja.tipos.find(function (x) { return x.id === id; });
                zona.appendChild(botonTipo(t, true));
            });
        }
    }

    function botonTipo(t, chip) {
        var b = document.createElement("button");
        b.type = "button";
        b.className = (chip ? "exp-chip" : "exp-tipo") + (t.id === tipoElegido ? " elegido" : "");
        b.setAttribute("role", "radio");
        b.setAttribute("aria-checked", t.id === tipoElegido ? "true" : "false");
        b.dataset.tipo = t.id;
        b.textContent = t.nombre;
        b.addEventListener("click", function () {
            tipoElegido = t.id;
            document.querySelectorAll("[data-tipo]").forEach(function (x) {
                var si = x.dataset.tipo === t.id;
                x.classList.toggle("elegido", si);
                x.setAttribute("aria-checked", si ? "true" : "false");
            });
        });
        return b;
    }

    $("filtro-tipos").addEventListener("input", pintarTipos);
    $("filtro-tipos").addEventListener("keydown", function (ev) {
        // Enter en el buscador elige el primero que queda, no envía el formulario.
        if (ev.key === "Enter") {
            ev.preventDefault();
            var primero = $("lista-tipos").querySelector("[data-tipo]");
            if (primero) primero.click();
        }
    });

    $("form-caja").addEventListener("submit", function (ev) {
        ev.preventDefault();
        if (ocupado) return;
        if (!tipoElegido) {
            mensaje("Elige el tipo de caja.", "error");
            return;
        }
        var boton = ev.submitter || this.querySelector("button[type=submit]");
        var peticion = {
            tipo: tipoElegido,
            numero: parseInt($("numero-caja").value, 10),
            palet: parseInt($("numero-palet").value, 10)
        };
        trabajando(boton, true);
        api("POST", "/caja", peticion).then(function (e) {
            estado = e;
            var lista = recientes().filter(function (id) { return id !== peticion.tipo; });
            lista.unshift(peticion.tipo);
            guardado("tiposRecientes", JSON.stringify(lista.slice(0, MAX_RECIENTES)));
            irATrabajo();
        }, fallo).finally(function () { trabajando(boton, false); });
    });

    function cambiarCaja() {
        if (ocupado) return;
        api("POST", "/caja/formulario").then(pintarCaja, fallo);
    }

    // ------------------------------------------------------------- trabajo

    function irATrabajo() {
        pintarEstado();
        cerrarFicha(false);
        mostrarPaso("trabajo");
        $("codigo").focus();
        cargarMaterial();
        if (!$("panel-cajas").hidden) cargarCajas();
    }

    function pintarEstado() {
        var erp = estado && estado.erp;
        var caja = estado && estado.caja;
        $("estado-expedicion").textContent = erp ? erp.expedicion : (estado ? estado.expedicion : "–");
        $("estado-caja").textContent = erp ? erp.caja : (caja ? caja.numero : "–");
        $("estado-palet").textContent = erp ? erp.palet : (caja ? caja.palet : "–");
        $("estado-tipo").textContent = caja && caja.tipoNombre ? "Caja de " + caja.tipoNombre : "";
    }

    // ---------------------------------------------- material (pendiente)

    function cargarMaterial() {
        return api("GET", "/material").then(function (lista) {
            material = lista || [];
            pintarMaterial();
            if (ficha) pintarPendienteFicha();
        }, function (error) {
            if (error.motivo === "SESION") fallo(error);
        });
    }

    function pintarMaterial() {
        var verServido = $("ver-servido").checked;
        var ul = $("lista-material");
        ul.innerHTML = "";
        var pendientes = material.filter(function (m) { return m.pendiente > 0; });
        var servidos = material.filter(function (m) { return !(m.pendiente > 0); });
        pendientes.concat(verServido ? servidos : []).forEach(function (m) {
            var li = document.createElement("li");
            var b = document.createElement("button");
            b.type = "button";
            b.className = "exp-item" + (m.pendiente > 0 ? "" : " servido");
            b.innerHTML = "<span class='exp-item-codigo'></span><span class='exp-item-desc'></span>"
                + "<span class='exp-item-cant'></span>";
            b.querySelector(".exp-item-codigo").textContent = m.codigo;
            b.querySelector(".exp-item-desc").textContent = m.descripcion || "";
            b.querySelector(".exp-item-cant").textContent = m.pendiente > 0
                ? "faltan " + numero(m.pendiente)
                : "servido " + numero(m.servida) + " de " + numero(m.necesaria);
            b.addEventListener("click", function () { consultar(m.codigo); });
            li.appendChild(b);
            ul.appendChild(li);
        });
        $("material-vacio").hidden = pendientes.length > 0 || (verServido && servidos.length > 0);
    }

    $("ver-servido").addEventListener("change", pintarMaterial);

    // --------------------------------------------------------- en cajas

    function cargarCajas() {
        $("lista-cajas").innerHTML = "<p class='ayuda'>Cargando…</p>";
        return api("GET", "/contenido").then(function (lineas) {
            pintarCajas(lineas || []);
        }, function (error) {
            $("lista-cajas").innerHTML = "";
            fallo(error);
        });
    }

    function pintarCajas(lineas) {
        var zona = $("lista-cajas");
        zona.innerHTML = "";
        $("cajas-vacio").hidden = lineas.length > 0;
        var actual = estado && estado.caja ? estado.caja.numero : null;
        var grupos = {};
        var orden = [];
        lineas.forEach(function (l) {
            var clave = l.caja + "|" + l.palet;
            if (!grupos[clave]) {
                grupos[clave] = { caja: l.caja, palet: l.palet, lineas: [] };
                orden.push(clave);
            }
            grupos[clave].lineas.push(l);
        });
        orden.sort(function (a, b) {
            var ga = grupos[a], gb = grupos[b];
            if ((ga.caja === actual) !== (gb.caja === actual)) return ga.caja === actual ? -1 : 1;
            return (gb.caja || 0) - (ga.caja || 0);
        });
        orden.forEach(function (clave) {
            var g = grupos[clave];
            var bloque = document.createElement("div");
            bloque.className = "exp-caja" + (g.caja === actual ? " actual" : "");
            var h = document.createElement("h3");
            h.textContent = "Caja " + g.caja + " · palet " + g.palet + (g.caja === actual ? " (abierta)" : "");
            bloque.appendChild(h);
            var ul = document.createElement("ul");
            ul.className = "exp-lista";
            g.lineas.forEach(function (l) {
                var li = document.createElement("li");
                li.className = "exp-linea";
                li.innerHTML = "<span class='exp-item-codigo'></span><span class='exp-item-desc'></span>"
                    + "<span class='exp-item-cant'></span>";
                li.querySelector(".exp-item-codigo").textContent = l.codigo;
                li.querySelector(".exp-item-desc").textContent = l.descripcion || "";
                li.querySelector(".exp-item-cant").textContent = numero(l.cantidad);
                ul.appendChild(li);
            });
            bloque.appendChild(ul);
            zona.appendChild(bloque);
        });
    }

    document.querySelectorAll(".exp-pestana").forEach(function (b) {
        b.addEventListener("click", function () { abrirPestana(b.dataset.pestana); });
    });

    function abrirPestana(nombre) {
        document.querySelectorAll(".exp-pestana").forEach(function (b) {
            var si = b.dataset.pestana === nombre;
            b.classList.toggle("activa", si);
            b.setAttribute("aria-selected", si ? "true" : "false");
        });
        $("panel-pendiente").hidden = nombre !== "pendiente";
        $("panel-cajas").hidden = nombre !== "cajas";
        if (nombre === "cajas") cargarCajas();
        if (nombre === "pendiente") cargarMaterial();
    }

    // ------------------------------------------------- autocompletado

    var sugerencias = [];
    var activa = -1;
    var temporizador = null;
    var consultaEnCurso = 0;

    $("codigo").addEventListener("input", function () {
        clearTimeout(temporizador);
        var q = this.value;
        if (!q.trim()) {
            cerrarSugerencias();
            return;
        }
        pintarSugerencias(delMaterial(q), q);
        temporizador = setTimeout(function () { buscarCatalogo(q); }, 150);
    });

    function delMaterial(q) {
        var n = normalizar(q), c = compacto(q);
        return material.filter(function (m) {
            return normalizar(m.codigo).indexOf(n) >= 0 || (c && compacto(m.codigo).indexOf(c) === 0)
                || normalizar(m.descripcion).indexOf(n) >= 0;
        }).sort(function (a, b) {
            return (b.pendiente > 0) - (a.pendiente > 0);
        }).map(function (m) {
            return { codigo: m.codigo, denominacion: m.descripcion, pendiente: m.pendiente, deExpedicion: true };
        });
    }

    function buscarCatalogo(q) {
        var mia = ++consultaEnCurso;
        api("GET", "/articulos?q=" + encodeURIComponent(q)).then(function (lista) {
            if (mia !== consultaEnCurso || $("codigo").value !== q) return;
            var propias = delMaterial(q);
            var vistos = {};
            propias.forEach(function (s) { vistos[s.codigo] = true; });
            (lista || []).forEach(function (s) {
                if (!vistos[s.codigo]) propias.push({ codigo: s.codigo, denominacion: s.denominacion });
            });
            pintarSugerencias(propias, q);
        }, function () { /* sin catálogo se sigue tecleando a mano */ });
    }

    function pintarSugerencias(lista, q) {
        sugerencias = lista.slice(0, MAX_SUGERENCIAS);
        activa = -1;
        var ul = $("sugerencias");
        ul.innerHTML = "";
        sugerencias.forEach(function (s, i) {
            var li = document.createElement("li");
            li.setAttribute("role", "option");
            li.id = "sugerencia-" + i;
            li.className = "exp-sugerencia" + (s.deExpedicion ? " de-expedicion" : "");
            li.innerHTML = "<span class='exp-item-codigo'></span><span class='exp-item-desc'></span>";
            li.querySelector(".exp-item-codigo").textContent = s.codigo;
            li.querySelector(".exp-item-desc").textContent = s.denominacion || "";
            if (s.deExpedicion) {
                var marca = document.createElement("span");
                marca.className = "exp-item-cant";
                marca.textContent = s.pendiente > 0 ? "faltan " + numero(s.pendiente) : "de la expedición";
                li.appendChild(marca);
            }
            // mousedown y no click: el click llega después del blur del campo, que ya ha cerrado la lista.
            li.addEventListener("mousedown", function (ev) {
                ev.preventDefault();
                consultar(s.codigo);
            });
            ul.appendChild(li);
        });
        ul.hidden = sugerencias.length === 0;
        $("codigo").setAttribute("aria-expanded", sugerencias.length ? "true" : "false");
    }

    function cerrarSugerencias() {
        sugerencias = [];
        activa = -1;
        $("sugerencias").hidden = true;
        $("sugerencias").innerHTML = "";
        $("codigo").setAttribute("aria-expanded", "false");
        $("codigo").removeAttribute("aria-activedescendant");
    }

    $("codigo").addEventListener("keydown", function (ev) {
        if (ev.key === "ArrowDown" || ev.key === "ArrowUp") {
            if (!sugerencias.length) return;
            ev.preventDefault();
            activa = (activa + (ev.key === "ArrowDown" ? 1 : -1) + sugerencias.length) % sugerencias.length;
            Array.prototype.forEach.call($("sugerencias").children, function (li, i) {
                li.classList.toggle("activa", i === activa);
            });
            this.setAttribute("aria-activedescendant", "sugerencia-" + activa);
        } else if (ev.key === "Escape") {
            cerrarSugerencias();
        }
    });

    $("codigo").addEventListener("blur", function () {
        setTimeout(cerrarSugerencias, 150);
    });

    $("form-articulo").addEventListener("submit", function (ev) {
        ev.preventDefault();
        var codigo = activa >= 0 && sugerencias[activa] ? sugerencias[activa].codigo : $("codigo").value;
        if (codigo.trim()) consultar(codigo);
    });

    // ------------------------------------------------------------ ficha

    function consultar(codigo) {
        if (ocupado) return;
        cerrarSugerencias();
        clearTimeout(temporizador);
        $("codigo").value = codigo.trim();
        var boton = document.querySelector(".exp-buscar");
        trabajando(boton, true);
        mensaje(null);
        api("POST", "/articulo/consultar", { codigo: codigo, forzar: $("forzar").checked }).then(function (f) {
            ficha = f;
            $("codigo").value = f.codigo;
            $("ficha-codigo").textContent = f.codigo;
            $("ficha-descripcion").textContent = f.denominacionCatalogo || f.descripcion || "";
            pintarPendienteFicha();
            $("cantidad").value = f.cantidadPropuesta != null ? numero(f.cantidadPropuesta).replace(/\./g, "") : "";
            $("form-ficha").hidden = false;
            if (f.erp) estado.erp = f.erp;
            pintarEstado();
            $("cantidad").focus();
            $("cantidad").select();
        }, function (error) {
            fallo(error);
            $("codigo").focus();
            $("codigo").select();
        }).finally(function () { trabajando(boton, false); });
    }

    function pintarPendienteFicha() {
        var m = ficha && material.find(function (x) { return x.codigo === ficha.codigo; });
        var zona = $("ficha-pendiente");
        if (!m) {
            zona.textContent = ficha ? "No está en el material de esta expedición." : "";
            zona.className = "exp-ficha-pendiente fuera";
            return;
        }
        zona.className = "exp-ficha-pendiente";
        zona.textContent = "Expedición: " + numero(m.necesaria) + " · servido " + numero(m.servida)
            + " · faltan " + numero(m.pendiente);
    }

    function cerrarFicha(avisarErp) {
        if (avisarErp && ficha) {
            api("POST", "/articulo/cancelar").catch(function () { /* se cancela sola al teclear otro */ });
        }
        ficha = null;
        $("form-ficha").hidden = true;
    }

    $("form-ficha").addEventListener("submit", function (ev) {
        ev.preventDefault();
        if (ocupado || !ficha) return;
        var boton = $("boton-anadir");
        var cantidad = $("cantidad").value.trim();
        var codigo = ficha.codigo;
        trabajando(boton, true);
        mensaje(null);
        api("POST", "/articulo/confirmar", { cantidad: cantidad }).then(function (r) {
            estado = r.estado;
            pintarEstado();
            mensaje("Añadido " + codigo + " × " + cantidad + " a la caja " + (estado.erp ? estado.erp.caja
                : estado.caja.numero) + ".", "ok");
            cerrarFicha(false);
            $("codigo").value = "";
            $("codigo").focus();
            cargarMaterial();
            if (!$("panel-cajas").hidden) cargarCajas();
        }, function (error) {
            if (error.motivo === "RESPUESTA_INCIERTA" || error.motivo === "SIN_RED") {
                // No se sabe si se grabó: NO se repite. Se cierra la ficha y se enseña lo que hay.
                cerrarFicha(false);
                mensaje(error.message + (error.motivo === "SIN_RED"
                    ? " No se sabe si la línea se ha grabado: mira «En cajas» antes de repetirla." : ""), "error");
                abrirPestana("cajas");
                return;
            }
            fallo(error);
            if (error.motivo === "DATOS") {
                $("cantidad").focus();
                $("cantidad").select();
            }
        }).finally(function () { trabajando(boton, false); });
    });

    // ----------------------------------------------------------- cámara

    var detector = null;
    var flujo = null;
    var buscandoCodigo = false;

    if ("BarcodeDetector" in window && navigator.mediaDevices && navigator.mediaDevices.getUserMedia) {
        $("boton-camara").hidden = false;
    }

    $("boton-camara").addEventListener("click", function () {
        try {
            detector = detector || new window.BarcodeDetector();
        } catch (e) {
            mensaje("Este navegador no sabe leer códigos de barras.", "error");
            return;
        }
        navigator.mediaDevices.getUserMedia({ video: { facingMode: "environment" } }).then(function (s) {
            flujo = s;
            var video = $("video-camara");
            video.srcObject = s;
            video.play();
            $("dialogo-camara").showModal();
            buscandoCodigo = true;
            leerFotograma();
        }, function () {
            mensaje("No se puede usar la cámara (permiso denegado o la página no va por HTTPS).", "error");
        });
    });

    function leerFotograma() {
        if (!buscandoCodigo) return;
        detector.detect($("video-camara")).then(function (codigos) {
            if (codigos.length && codigos[0].rawValue) {
                var leido = codigos[0].rawValue.trim();
                cerrarCamara();
                consultar(leido);
                return;
            }
            setTimeout(leerFotograma, 200);
        }, function () { setTimeout(leerFotograma, 400); });
    }

    function cerrarCamara() {
        buscandoCodigo = false;
        if (flujo) flujo.getTracks().forEach(function (t) { t.stop(); });
        flujo = null;
        if ($("dialogo-camara").open) $("dialogo-camara").close();
    }

    $("dialogo-camara").addEventListener("close", cerrarCamara);

    // ---------------------------------------------------------- acciones

    raiz.addEventListener("click", function (ev) {
        var boton = ev.target.closest("[data-accion]");
        if (!boton) return;
        switch (boton.dataset.accion) {
            case "salir": salir(); break;
            case "otra-expedicion": cerrarFicha(true); mostrarPaso("expedicion"); break;
            case "cambiar-caja": cerrarFicha(true); cambiarCaja(); break;
            case "volver-trabajo": irATrabajo(); break;
            case "cancelar-ficha":
                cerrarFicha(true);
                $("codigo").focus();
                $("codigo").select();
                break;
            case "cerrar-camara": cerrarCamara(); break;
        }
    });

    arrancar();
})();
