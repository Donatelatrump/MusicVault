#!/bin/sh
set -e

# Persistir configuración WARP en el volumen de datos de Fly.io
export MUSICVAULT_WARP_DIR="/data/.data/warp"
mkdir -p "$MUSICVAULT_WARP_DIR/bin"

# Instalar y verificar WARP (descarga binarios si faltan, registra dispositivo, genera perfil)
python warp_setup.py

# Iniciar bot con proxy WARP activo
exec python warp_main.py
