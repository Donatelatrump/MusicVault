"""KataBump entry point: verify WARP before starting MusicVault."""
import os
from pathlib import Path
from musicvault_discord.warp import WarpProxy, PROXY

if __name__ == '__main__':
    os.umask(0o077)
    # Persistir configuración WARP en el volumen de datos para no re-registrar
    # el dispositivo en cada reinicio del contenedor.
    data_dir = Path(os.environ.get('MUSICVAULT_BOT_DATA_DIR', '/data')).resolve()
    os.environ['MUSICVAULT_WARP_DIR'] = str(data_dir / '.data' / 'warp')
    with WarpProxy():
        os.environ['MUSICVAULT_MEDIA_PROXY'] = PROXY
        os.environ['MUSICVAULT_HTTP_PROXY'] = PROXY
        from musicvault_discord.bot import main
        main()
