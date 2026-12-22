/*
 * Pantalla /expediciones: la entrega de material al ERP desde el móvil o el PC.
 *
 * Cuatro pasos (entrar, expedición, caja, artículos) sobre la API JSON de
 * /expediciones/api, que por detrás pulsa los botones del programa viejo del
 * ERP. Lo que se recuerda en el navegador (usuario, última expedición)
 * es solo comodidad: sin localStorage todo funciona igual.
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
            var error = new Error("No s'arriba a aquest programa: revisa la connexió del mòbil a la xarxa.");
            error.motivo = "SIN_RED";
            throw error;
        });
    }

    /** Trata un error de la API: la sesión perdida vuelve a la pantalla de entrar. */
    function fallo(error) {
        if (error.motivo === "SESION") {
            estado = null;
            mostrarPaso("entrar");
            mensaje(error.message + ". Torna a entrar.", "error");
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
                boton.textContent = "Un moment…";
            } else if (boton.dataset.texto) {
                boton.textContent = boton.dataset.texto;
            }
        }
    }

    function mostrarPaso(paso) {
        ["entrar", "expedicion", "caja", "trabajo"].forEach(function (p) {
            $("paso-" + p).hidden = p !== paso;
        });
        // Solo el paso de trabajo usa el ancho del PC (artículo a la izquierda, listas a la derecha).
        raiz.classList.toggle("exp-ancha", paso === "trabajo");
        if (paso === "entrar") {
            $("usuario").value = $("usuario").value || guardado("usuario") || "";
            ($("usuario").value ? $("password") : $("usuario")).focus();
        } else if (paso === "expedicion") {
            var ultima = guardado("ultima");
            var input = $("numero-expedicion");
            if (estado && estado.expedicion) input.value = estado.expedicion;
            else if (ultima && !input.value) input.value = ultima;
            $("ultima-expedicion").hidden = !ultima;
            $("ultima-expedicion").textContent = ultima ? "L'última oberta en aquest dispositiu: " + ultima : "";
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
            paletDeCaja = {};
            mensaje("Has sortit de l'ERP.", "ok");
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
            paletDeCaja = {};
            pintarCaja(f);
        }, fallo).finally(function () { trabajando(boton, false); });
    });

    // ---------------------------------------------------------------- caja

    /** Caja → palet, de lo último leído en «En cajas»: al elegir una caja hecha se le pone su palet. */
    var paletDeCaja = {};

    function pintarCaja(f) {
        formularioCaja = f;
        estado = f.estado;
        var abierta = estado.caja;
        $("caja-expedicion").textContent = "· expedició " + estado.expedicion;
        $("volver-trabajo").hidden = !abierta;

        var propuesta = f.cajaPropuesta || 1;
        var palet = f.paletPropuesto || (abierta ? abierta.palet : 1);
        $("numero-caja").value = abierta ? abierta.numero : propuesta;
        $("numero-palet").value = palet;

        // Atajos: un botón por cada caja ya hecha (de la 1 a la última que propone el
        // ERP, más las que se hayan visto en «En cajas») y una nueva detrás de la última.
        var ultima = abierta ? Math.max(abierta.numero, propuesta) : propuesta;
        var hechas = {};
        for (var n = 1; n <= ultima; n++) hechas[n] = true;
        Object.keys(paletDeCaja).forEach(function (c) { hechas[c] = true; });
        var numeros = Object.keys(hechas).map(Number).filter(function (c) { return c > 0; })
            .sort(function (a, b) { return a - b; });
        var nueva = Math.max(ultima, numeros.length ? numeros[numeros.length - 1] : 0) + 1;
        var atajos = $("atajos-caja");
        atajos.innerHTML = "";
        numeros.forEach(function (c) {
            atajos.appendChild(botonCaja(c, String(c), "Continua a la caixa " + c));
        });
        atajos.appendChild(botonCaja(nueva, "Caixa nova: " + nueva, "Obre la caixa nova " + nueva));
        marcarAtajo();

        tipoElegido = abierta ? abierta.tipo : f.tipoPropuesto;
        $("filtro-tipos").value = "";
        pintarTipos();
        mostrarPaso("caja");
        mensaje(null);
    }

    function botonCaja(numeroCaja, texto, titulo) {
        var b = document.createElement("button");
        b.type = "button";
        b.className = "mini exp-atajo";
        b.textContent = texto;
        b.title = titulo;
        b.dataset.caja = numeroCaja;
        b.addEventListener("click", function () {
            $("numero-caja").value = numeroCaja;
            if (paletDeCaja[numeroCaja]) $("numero-palet").value = paletDeCaja[numeroCaja];
            marcarAtajo();
        });
        return b;
    }

    /** Resalta el botón de la caja que está escrita en «Nº de caja». */
    function marcarAtajo() {
        var actual = $("numero-caja").value;
        $("atajos-caja").querySelectorAll("[data-caja]").forEach(function (b) {
            var si = b.dataset.caja === actual;
            b.classList.toggle("elegido", si);
            b.setAttribute("aria-pressed", si ? "true" : "false");
        });
    }

    $("numero-caja").addEventListener("input", marcarAtajo);

    /**
     * El filtro va por posición: «60» deja las cajas cuya primera medida empieza
     * por 60, «60 40» además la segunda por 40, y así. Un tipo que no son tres
     * medidas pasa si contiene lo tecleado.
     */
    function pasaFiltro(t, filtro) {
        if (!filtro.length) return true;
        var medidas = normalizar(t.nombre).split(" X ");
        if (medidas.length !== 3) return normalizar(t.nombre).indexOf(filtro.join(" ")) >= 0;
        return filtro.length <= 3 && filtro.every(function (f, i) { return medidas[i].indexOf(f) === 0; });
    }

    function pintarTipos() {
        var filtro = normalizar($("filtro-tipos").value).replace(/[X×*]/g, " ").replace(/\./g, ",")
            .split(/\s+/).filter(Boolean);
        var quedan = formularioCaja.tipos.filter(function (t) { return pasaFiltro(t, filtro); });
        // Si el elegido no pasa el filtro, se elige el primero que queda: lo que se ve es lo que se envía.
        if (filtro.length && quedan.length && !quedan.some(function (t) { return t.id === tipoElegido; })) {
            tipoElegido = quedan[0].id;
        }
        var select = $("tipo-caja");
        select.innerHTML = "";
        if (!quedan.some(function (t) { return t.id === tipoElegido; })) {
            var nada = document.createElement("option");
            nada.value = "";
            nada.textContent = quedan.length ? "— Tria el tipus de caixa —" : "— Cap amb aquestes mides —";
            select.appendChild(nada);
        }
        var masUsadas = quedan.filter(function (t) { return t.masUsada; });
        var resto = quedan.filter(function (t) { return !t.masUsada; });
        [["Les més usades", masUsadas], [masUsadas.length ? "Totes les altres" : null, resto]].forEach(function (g) {
            if (!g[1].length) return;
            var destino = select;
            if (g[0]) {
                destino = document.createElement("optgroup");
                destino.label = g[0];
                select.appendChild(destino);
            }
            g[1].forEach(function (t) {
                var o = document.createElement("option");
                o.value = t.id;
                o.textContent = t.nombre;
                destino.appendChild(o);
            });
        });
        select.value = quedan.some(function (t) { return t.id === tipoElegido; }) ? tipoElegido : "";
        $("tipos-vacio").hidden = quedan.length > 0;
    }

    $("tipo-caja").addEventListener("change", function () { tipoElegido = this.value || null; });
    $("filtro-tipos").addEventListener("input", pintarTipos);
    $("filtro-tipos").addEventListener("keydown", function (ev) {
        // Enter en el filtro no envía el formulario: aceptar un número de caja nuevo la crea en el ERP.
        if (ev.key === "Enter") {
            ev.preventDefault();
            $("tipo-caja").focus();
        }
    });

    $("form-caja").addEventListener("submit", function (ev) {
        ev.preventDefault();
        if (ocupado) return;
        // Lo que se ve en el desplegable, no lo último elegido: con un filtro sin resultados está vacío.
        tipoElegido = $("tipo-caja").value || null;
        if (!tipoElegido) {
            mensaje("Tria el tipus de caixa.", "error");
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
            paletDeCaja[peticion.numero] = peticion.palet;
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
        $("estado-tipo").textContent = caja && caja.tipoNombre ? "Caixa de " + caja.tipoNombre : "";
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

    /** Solo lo que falta: la casilla de «ver también lo servido» se quitó (petición del usuario). */
    function pintarMaterial() {
        var ul = $("lista-material");
        ul.innerHTML = "";
        var pendientes = material.filter(function (m) { return m.pendiente > 0; });
        pendientes.forEach(function (m) {
            var li = document.createElement("li");
            var b = document.createElement("button");
            b.type = "button";
            b.className = "exp-item";
            pintarLinea(b, m.codigo, m.descripcion, "falten " + numero(m.pendiente));
            b.addEventListener("click", function () { consultar(m.codigo); });
            li.appendChild(b);
            ul.appendChild(li);
        });
        $("material-vacio").hidden = pendientes.length > 0;
    }

    /**
     * Una línea de Material o de En cajas: la referencia y, en la misma línea, la
     * descripción tras «tab — tab» (los tabuladores se conservan al copiar); la
     * cantidad a la derecha.
     */
    function pintarLinea(elemento, codigo, descripcion, cantidad) {
        elemento.innerHTML = "<span class='exp-item-texto'><span class='exp-item-codigo'></span>"
            + "<span class='exp-item-sep'></span><span class='exp-item-desc'></span></span>"
            + "<span class='exp-item-cant'></span>";
        elemento.querySelector(".exp-item-codigo").textContent = codigo;
        elemento.querySelector(".exp-item-sep").textContent = descripcion ? "\t\u2014\t" : "";
        elemento.querySelector(".exp-item-desc").textContent = descripcion || "";
        elemento.querySelector(".exp-item-cant").textContent = cantidad;
    }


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
            if (l.caja && l.palet) paletDeCaja[l.caja] = l.palet;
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
            h.textContent = "Caixa " + g.caja + " · palet " + g.palet + (g.caja === actual ? " (oberta)" : "");
            bloque.appendChild(h);
            var ul = document.createElement("ul");
            ul.className = "exp-lista";
            g.lineas.forEach(function (l) {
                var li = document.createElement("li");
                li.className = "exp-linea";
                pintarLinea(li, l.codigo, l.descripcion, numero(l.cantidad));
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
                marca.textContent = s.pendiente > 0 ? "falten " + numero(s.pendiente) : "de l'expedició";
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
        api("POST", "/articulo/consultar", { codigo: codigo, forzar: true }).then(function (f) {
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
            zona.textContent = ficha ? "No és al material d'aquesta expedició." : "";
            zona.className = "exp-ficha-pendiente fuera";
            return;
        }
        zona.className = "exp-ficha-pendiente";
        zona.textContent = "Expedició: " + numero(m.necesaria) + " · servit " + numero(m.servida)
            + " · falten " + numero(m.pendiente);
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
            mensaje("Afegit " + codigo + " × " + cantidad + " a la caixa " + (estado.erp ? estado.erp.caja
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
                    ? " No se sap si la línia s'ha gravat: mira «En caixes» abans de repetir-la." : ""), "error");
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
            mensaje("Aquest navegador no sap llegir codis de barres.", "error");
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
            mensaje("No es pot fer servir la càmera (permís denegat o la pàgina no va per HTTPS).", "error");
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

    // ------------------------------------------------- partes fijas al bajar

    /**
     * La cabecera, la barra de la caja y las pestañas se quedan fijas una debajo
     * de otra (estilo.css); cada una necesita la altura de las de encima, que
     * cambia con el ancho (la barra pasa a dos líneas en el móvil).
     */
    function medirFijos() {
        var cabecera = document.querySelector("body > header.cabecera");
        var barra = $("barra-estado");
        var raizCss = document.documentElement.style;
        raizCss.setProperty("--exp-alto-cabecera", (cabecera ? cabecera.offsetHeight : 0) + "px");
        raizCss.setProperty("--exp-alto-barra", (barra.offsetHeight || 0) + "px");
    }

    if ("ResizeObserver" in window) {
        var observador = new ResizeObserver(medirFijos);
        var cabeceraPagina = document.querySelector("body > header.cabecera");
        if (cabeceraPagina) observador.observe(cabeceraPagina);
        observador.observe($("barra-estado"));
    } else {
        window.addEventListener("resize", medirFijos);
    }
    medirFijos();

    arrancar();
})();
