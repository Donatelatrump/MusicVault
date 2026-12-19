"""KataBump entry point: verify WARP and Java before starting MusicVault."""
import os
import subprocess
import sys
from pathlib import Path
from musicvault_discord.warp import WarpProxy, PROXY

def ensure_java():
    """Verifica que Java esté instalado y disponible; si no, intenta instalarlo."""
    java = Path(os.environ.get('MUSICVAULT_NEWPIPE_JAVA', '/usr/bin/java'))
    if java.is_file():
        print(f'Java encontrado: {java}', flush=True)
        return True
    print('Java no encontrado; intentando instalar openjdk-21-jre-headless...', flush=True)
    result = subprocess.run(
        ['apt-get', 'update', '-qq'],
        check=False, capture_output=True, text=True, timeout=120
    )
    if result.returncode != 0:
        print(f'WARNING: apt-get update falló (código {result.returncode})', flush=True)
    result = subprocess.run(
        ['apt-get', 'install', '-y', '--no-install-recommends', 'openjdk-21-jre-headless'],
        check=False, capture_output=True, text=True, timeout=300
    )
    if result.returncode != 0:
        print(f'WARNING: No se pudo instalar Java (código {result.returncode}); NewPipe no estará disponible', flush=True)
        return False
    if not java.is_file():
        print(f'WARNING: Java instalado pero no en {java}', flush=True)
        return False
    print(f'Java instalado: {java}', flush=True)
    return True

def ensure_newpipe_bridge():
    """Verifica que bridge.jar y las librerías de NewPipe existan."""
    base = Path(__file__).resolve().parent.parent
    bridge = base / 'musicvault_core' / 'musicvault' / 'runtime' / 'newpipe' / 'bridge.jar'
    lib_dir = bridge.parent / 'lib'
    if bridge.is_file() and lib_dir.is_dir():
        jars = [f for f in lib_dir.iterdir() if f.suffix == '.jar']
        print(f'NewPipe bridge OK: {bridge} ({len(jars)} jars)', flush=True)
        return True
    print(f'WARNING: NewPipe bridge no disponible en {bridge}; NewPipe no estará disponible', flush=True)
    return False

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
    # Verificar/instalar Java para NewPipe
    ensure_java()
    ensure_newpipe_bridge()
    with WarpProxy():
        os.environ['MUSICVAULT_MEDIA_PROXY'] = PROXY
        os.environ['MUSICVAULT_HTTP_PROXY'] = PROXY
        from musicvault_discord.bot import main
        main()
