#!/bin/sh
set -e

# Persistir configuración WARP en el volumen de datos de Fly.io
export MUSICVAULT_WARP_DIR="/data/.data/warp"
mkdir -p "$MUSICVAULT_WARP_DIR/bin"

# Cookies de YouTube para bypass de bot detection (opcional, setear via fly secrets)
if [ -f "$MUSICVAULT_WARP_DIR/youtube_cookies.txt" ]; then
    export MUSICVAULT_NEWPIPE_COOKIES="$(cat "$MUSICVAULT_WARP_DIR/youtube_cookies.txt")"
fi

# Instalar y verificar WARP (descarga binarios si faltan, registra dispositivo, genera perfil)
python warp_setup.py

# Iniciar bot con proxy WARP activo
exec python warp_main.py
