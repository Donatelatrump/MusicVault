"""KataBump entry point: verify WARP before starting MusicVault."""
import os
import subprocess
import sys
from pathlib import Path
from musicvault_discord.warp import WarpProxy, PROXY

if __name__ == '__main__':
    os.umask(0o077)
    # Persistir configuración WARP en el volumen de datos para no re-registrar
    # el dispositivo en cada reinicio del contenedor.
    data_dir = Path(os.environ.get('MUSICVAULT_BOT_DATA_DIR', '/data')).resolve()
    os.environ['MUSICVAULT_WARP_DIR'] = str(data_dir / '.data' / 'warp')
    warp_dir = Path(os.environ['MUSICVAULT_WARP_DIR'])
    config = warp_dir / 'wireproxy.conf'
    binary = warp_dir / 'bin' / 'wireproxy'
    if not config.is_file() or not binary.is_file():
        print('WARP not configured; running warp_setup.py first...', flush=True)
        setup = Path(__file__).resolve().parent / 'warp_setup.py'
        result = subprocess.run([sys.executable, str(setup)], check=False)
        if result.returncode != 0:
            raise SystemExit(f'warp_setup.py failed with exit code {result.returncode}')
    # Auto-detect ffmpeg via imageio-ffmpeg if not set in .env
    if not os.environ.get('MUSICVAULT_FFMPEG'):
        try:
            from imageio_ffmpeg import get_ffmpeg_exe
            os.environ['MUSICVAULT_FFMPEG'] = get_ffmpeg_exe()
            print(f'FFmpeg auto-detected: {os.environ["MUSICVAULT_FFMPEG"]}', flush=True)
        except Exception:
            print('WARNING: imageio-ffmpeg not available; set MUSICVAULT_FFMPEG manually in .env', flush=True)
    with WarpProxy():
        os.environ['MUSICVAULT_MEDIA_PROXY'] = PROXY
        os.environ['MUSICVAULT_HTTP_PROXY'] = PROXY
        from musicvault_discord.bot import main
        main()
