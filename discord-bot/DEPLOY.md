# MusicVault Discord Bot - Deployment & Changes Guide

## Resumen de Cambios Aplicados

### Fixes Críticos
1. **Triple logging eliminado** - Removido handler `on_interaction` innecesario + silenciados loggers de discord.py (`discord.gateway`, `discord.client`, `discord.voice_state`, `discord.player`) a WARNING
2. **AttributeError en `on_interaction`** - Removido completamente (CommandTree maneja interacciones automáticamente)
3. **FFmpeg `buffer_size not found`** - Opción inválida removida de `ffmpeg_input_options()`

### Mejoras de Reproducción
1. **Retry logic en `resolve()`** - Hasta 3 intentos con backoff exponencial (1s, 2s, 3s)
2. **Prefetch del siguiente track** - Resuelve URL en background mientras suena el actual (`_prefetch_next()`)
3. **Cache persistente SQLite** - Streams TTL 3 min, Media TTL 24h, clave estable `track.id` (SHA256)
4. **Auto-retry en errores 403/TLS** - Player detecta errores recuperables, invalida cache y reintenta con URL fresca (máx 2 reintentos)
5. **Bitrate configurable** - Variable de entorno `MUSICVAULT_BITRATE` (64-256 kbps, default 128)
5. **Timeout búsqueda** - 35s → 60s
6. **Mejor manejo errores** - En `/reproducir` y `/elegir`

### Comandos Disponibles
| Comando | Descripción |
|---------|-------------|
| `/reproducir <consulta>` | Busca canciones o añade enlace YouTube a la cola |
| `/elegir <número>` | Añade resultado de búsqueda anterior a la cola |
| `/cola` | Muestra canción actual y siguientes |
| `/pausa` | Pausa reproducción |
| `/seguir` | Reanuda reproducción pausada |
| `/saltar` | Salta canción actual |
| `/salir` | Vacía cola y desconecta bot |
| `/cache` | Estadísticas de cache (streams/media) |
| `/bitrate <64-256>` | Cambia bitrate de audio (aplica en siguiente canción) |

---

## Configuración

### Variables de Entorno (.env)
```env
DISCORD_TOKEN=tu_token_aqui
DISCORD_GUILD_ID=868606906707640330  # Opcional: sync inmediato en guild de pruebas
MUSICVAULT_MAX_PLAYERS=1              # Sesiones simultáneas máximas
MUSICVAULT_BITRATE=128                # Bitrate Opus (64-256)
MUSICVAULT_BOT_DATA_DIR=/ruta/datos   # Opcional: directorio datos del bot
MUSICVAULT_MEDIA_PROXY=               # Opcional: proxy HTTP local
```

### Estructura de Directorios
```
discord-bot/
├── .venv/                 # Virtual environment
├── .data/
│   ├── bot.sqlite3        # DB principal (MusicVault)
│   └── bot-cache/
│       ├── streams/
│       │   └── streams.sqlite3    # Cache URLs streams (TTL 3 min)
│       └── media/
│           └── media.sqlite3      # Cache archivos media (TTL 24h)
├── musicvault_discord/    # Código del bot
├── main.py                # Entry point
├── start_bot.sh           # Script inicio con konsole + tail -f
├── pyproject.toml
└── requirements.txt
```

---

## Inicio Local

### Desarrollo
```bash
cd /home/donatelatrump/Desktop/MusicVault/discord-bot
source .venv/bin/activate
python main.py
```

### Con Log en Vivo (konsole)
```bash
./start_bot.sh
```
Abre konsole con `tail -f bot.log` y el bot ejecutándose.

### Background (nohup)
```bash
nohup .venv/bin/python main.py > bot.log 2>&1 &
```

Ver logs: `tail -f bot.log`

---

## Deploy en Producción (Gratuito)

### 1. Oracle Cloud Free Tier (RECOMENDADO)
**Specs**: 4 ARM Ampere cores, 24 GB RAM, IP dedicada, siempre gratis

```bash
# En VM Ubuntu 22.04:
sudo apt update && sudo apt install -y python3.12 python3.12-venv ffmpeg git

git clone <tu-repo>
cd MusicVault/discord-bot

python3.12 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt

cp .env.example .env
# Editar .env con tu token

# Systemd service para auto-restart:
sudo tee /etc/systemd/system/musicvault-bot.service << 'EOF'
[Unit]
Description=MusicVault Discord Bot
After=network.target

[Service]
Type=simple
User=ubuntu
WorkingDirectory=/home/ubuntu/MusicVault/discord-bot
Environment=PATH=/home/ubuntu/MusicVault/discord-bot/.venv/bin
ExecStart=/home/ubuntu/MusicVault/discord-bot/.venv/bin/python main.py
Restart=always
RestartSec=10
StandardOutput=append:/home/ubuntu/MusicVault/discord-bot/bot.log
StandardError=append:/home/ubuntu/MusicVault/discord-bot/bot.log

[Install]
WantedBy=multi-user.target
EOF

sudo systemctl daemon-reload
sudo systemctl enable musicvault-bot
sudo systemctl start musicvault-bot

# Ver logs:
journalctl -u musicvault-bot -f
```

### 2. Fly.io
```bash
# Install flyctl
curl -L https://fly.io/install.sh | sh

# En discord-bot/:
fly launch
# Seleccionar: Dockerfile, región cercana, sin DB, sin Redis

# Configurar secrets:
fly secrets set DISCORD_TOKEN=xxx DISCORD_GUILD_ID=xxx

# Deploy:
fly deploy

# Logs:
fly logs
```

**Dockerfile para Fly.io/Railway/Render:**
```dockerfile
FROM python:3.12-slim

RUN apt-get update && apt-get install -y --no-install-recommends \
    ffmpeg \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app

COPY pyproject.toml requirements.txt ./
RUN pip install --no-cache-dir -r requirements.txt

COPY . .

ENV PYTHONUNBUFFERED=1

CMD ["python", "main.py"]
```

### 3. Railway
```bash
# Conectar repo GitHub en railway.app
# Variables de entorno en Settings > Variables
# Deploy automático en push
```

### 4. Render (Web Service)
```yaml
# render.yaml en raíz del repo:
services:
  - type: web
    name: musicvault-bot
    env: python
    buildCommand: pip install -r discord-bot/requirements.txt
    startCommand: cd discord-bot && python main.py
    envVars:
      - key: DISCORD_TOKEN
        sync: false
      - key: DISCORD_GUILD_ID
        sync: false
```

---

## Troubleshooting

### Bot no responde a comandos
1. Verificar que `/reproducir` aparece en Discord (sync de comandos)
2. Revisar logs: `grep "Interaction received" bot.log`
3. Verificar permisos: bot necesita "Conectar" y "Hablar" en canal de voz

### Error 403 / TLS / Connection reset
- **Ya manejado automáticamente**: Player invalida cache y reintenta con URL fresca (máx 2 veces)
- Si persiste: URL de YouTube expiró o IP bloqueada temporalmente
- Verificar: `grep "Retrying" bot.log`

### Cache
- Ver stats: `/cache` en Discord
- Limpiar manual: `rm -rf .data/bot-cache/`

### FFmpeg errors
```
Option buffer_size not found  -> Ya fixado (opción removida)
Error parsing Opus packet    -> Normal en cortes de red, se recupera solo
Server returned 403 Forbidden -> URL expirada, retry automático
```

---

## Arquitectura del Código

```
musicvault_discord/
├── __init__.py
├── bot.py           # MusicBot, comandos slash, voice handling
├── player.py        # GuildPlayer, queue, prefetch, retry logic
├── provider.py      # MusicProvider, resolve con cache + retry
├── cache.py         # CombinedCache (StreamCache + MediaCache) SQLite
├── media.py         # FFmpeg options (input/output)
├── choices.py       # Searches, SongPicker (UI selección)
├── errors.py        # Manejo errores sin exponer URLs
└── runtime.py       # Preparación entorno (FFmpeg, yt-dlp, Node.js)
```

### Flujo de Reproducción
1. `/reproducir` -> `provider.search_many()` -> resultados
2. Usuario elige -> `player.enqueue(track)`
3. `GuildPlayer._run()` -> `provider.resolve(track)` -> URL stream
4. `discord.FFmpegOpusAudio(url)` -> `voice.play()`
5. Durante playback: `_prefetch_next()` resuelve siguiente track en background
6. Al terminar: `after` callback -> siguiente track de cola

---

## Actualizar Bot

```bash
cd /home/donatelatrump/Desktop/MusicVault/discord-bot
git pull
source .venv/bin/activate
pip install -r requirements.txt  # por si hay nuevas deps
# Reiniciar:
pkill -f "main.py"
nohup .venv/bin/python main.py > bot.log 2>&1 &
# O con systemd:
sudo systemctl restart musicvault-bot
```

---

## Notas Importantes

- **IPs compartidas (Replit, Railway gratis, Render gratis)** suelen estar rate-limited/baneadas por YouTube
- **Oracle Cloud Free Tier** da IP dedicada - mejor para YouTube
- **Cache TTL 3 min** balance entre reutilizar URLs y evitar 403 por expiración
- **Máx 1 sesión simultánea** (`MUSICVAULT_MAX_PLAYERS=1`) por limitación de hosting gratuito
- **Bitrate 128kbps Opus** buen balance calidad/ancho de banda Discord