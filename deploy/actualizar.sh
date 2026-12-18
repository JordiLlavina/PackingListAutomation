#!/usr/bin/env bash
# Actualiza la aplicación de packing list en el servidor Linux (apartado 8 de
# INSTALACION-SERVIDOR.md): para el servicio, copia la base de datos, cambia el
# jar, vuelve a arrancar y, si la aplicación nueva contesta, hace limpieza.
#
# Uso:  sudo ./actualizar.sh [ruta-del-jar-nuevo]
#   Sin argumento, coge /tmp/packing-list-ami-1.0.0-SNAPSHOT.jar (donde lo deja
#   el scp del apartado 3).
#
# Limpieza (solo si la aplicación nueva contesta tras arrancar):
#   - borra las copias datos-copia-* anteriores y deja solo la que acaba de hacer;
#   - borra el jar nuevo de /tmp, que en Ubuntu vive en la RAM (tmpfs).
# Si la aplicación no contesta, no borra nada: la copia y el jar anterior siguen
# ahí para volver atrás.
#
# Si cualquier paso falla, el script se detiene ahí y no sigue a ciegas.
set -euo pipefail

JAR_NUEVO="${1:-/tmp/packing-list-ami-1.0.0-SNAPSHOT.jar}"
SERVICIO="packinglist"
CARPETA="/opt/packinglist"
JAR="$CARPETA/packinglist.jar"
DATOS="$CARPETA/datos"
COPIA="$CARPETA/datos-copia-$(date +%F)"
URL_PRUEBA="http://localhost:8080/menu"
ESPERA_MAXIMA=180   # segundos: con una migración de Flyway el arranque tarda más

if [[ "$(id -u)" -ne 0 ]]; then
    echo "Hay que ejecutarlo con sudo: sudo $0 ${1:-}" >&2
    exit 1
fi

if [[ ! -f "$JAR_NUEVO" ]]; then
    echo "No existe el jar nuevo: $JAR_NUEVO" >&2
    echo "Cópialo antes con scp (apartado 3) o pasa la ruta como argumento." >&2
    exit 1
fi

echo "==> Parando el servicio $SERVICIO"
systemctl stop "$SERVICIO"

COPIA_HECHA=""
if [[ -d "$DATOS" ]]; then
    if [[ -e "$COPIA" ]]; then
        # Segunda actualización el mismo día: no pisar la copia de la mañana.
        COPIA="$COPIA-$(date +%H%M%S)"
    fi
    echo "==> Copiando la base de datos a $COPIA"
    cp -r "$DATOS" "$COPIA"
    COPIA_HECHA="$COPIA"
else
    echo "==> No hay carpeta $DATOS (primer arranque): no hay nada que copiar"
fi

if [[ -f "$JAR" ]]; then
    echo "==> Guardando el jar actual como $JAR.anterior (por si hay que volver atrás)"
    cp "$JAR" "$JAR.anterior"
fi

echo "==> Instalando $JAR_NUEVO como $JAR"
cp "$JAR_NUEVO" "$JAR"
chown packinglist:packinglist "$JAR"

echo "==> Arrancando el servicio $SERVICIO"
systemctl start "$SERVICIO"

echo "==> Esperando a que la aplicación conteste en $URL_PRUEBA (hasta $ESPERA_MAXIMA s)"
CONTESTA=""
for (( t = 0; t < ESPERA_MAXIMA; t += 5 )); do
    CODIGO="$(curl -s -o /dev/null -w '%{http_code}' --max-time 5 "$URL_PRUEBA" || true)"
    if [[ "$CODIGO" == "200" ]]; then
        CONTESTA="si"
        break
    fi
    sleep 5
done

if [[ -z "$CONTESTA" ]]; then
    echo >&2
    echo "La aplicación no contesta tras $ESPERA_MAXIMA s: NO se ha borrado nada." >&2
    echo "Mira el log con:  sudo journalctl -u $SERVICIO -n 200" >&2
    echo "Para volver atrás: parar el servicio, restaurar $JAR.anterior sobre $JAR" >&2
    echo "y la carpeta ${COPIA_HECHA:-(no hay copia)} sobre $DATOS, y arrancar." >&2
    exit 1
fi
echo "    Contesta."

if [[ -n "$COPIA_HECHA" ]]; then
    echo "==> Borrando las copias de la base anteriores a $COPIA_HECHA"
    find "$CARPETA" -maxdepth 1 -type d -name 'datos-copia-*' ! -path "$COPIA_HECHA" \
        -print -exec rm -rf {} +
fi

if [[ "$JAR_NUEVO" == /tmp/* ]]; then
    echo "==> Borrando $JAR_NUEVO (en /tmp ocupa RAM)"
    rm -f "$JAR_NUEVO"
fi

echo
echo "Hecho. Queda una sola copia de la base: ${COPIA_HECHA:-(ninguna, era el primer arranque)}"
echo "Para volver atrás: parar el servicio, restaurar $JAR.anterior sobre $JAR"
echo "y esa copia sobre $DATOS, y arrancar."
