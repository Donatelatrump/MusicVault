"""KataBump entry point: verify WARP and Java before starting MusicVault."""
import os
import subprocess
import sys
import tarfile
from pathlib import Path
from musicvault_discord.warp import WarpProxy, PROXY

# Posibles ubicaciones del ejecutable Java (portable o sistema)
JAVA_CANDIDATES = [
    Path('/home/container/jre/bin/java'),
    Path('/home/jre/bin/java'),
    Path('./jre/bin/java'),
    Path('/home/container/jdk-21.0.5+11-jre/bin/java'),
    Path(os.environ.get('MUSICVAULT_NEWPIPE_JAVA', '/usr/bin/java')),
]

# Posibles ubicaciones del archivo tar.gz del JRE
JRE_TAR_CANDIDATES = [
    Path('/home/container/jre21.tar.gz'),
    Path('/home/jre21.tar.gz'),
    Path('./jre21.tar.gz'),
    Path.home() / 'jre21.tar.gz',
]

# Posibles ubicaciones de bridge.jar
BRIDGE_CANDIDATES = [
    Path('/home/container/musicvault_core/musicvault/runtime/newpipe/bridge.jar'),
    Path('/home/musicvault_core/musicvault/runtime/newpipe/bridge.jar'),
    Path('./musicvault_core/musicvault/runtime/newpipe/bridge.jar'),
]

LIB_DIR_CANDIDATES = [
    Path('/home/container/musicvault_core/musicvault/runtime/newpipe/lib'),
    Path('/home/musicvault_core/musicvault/runtime/newpipe/lib'),
    Path('./musicvault_core/musicvault/runtime/newpipe/lib'),
]


def _scan_for_java(base: Path):
    """Busca recursivamente cualquier bin/java bajo base (para JRE portable extraído)."""
    try:
        for entry in base.iterdir():
            java_bin = entry / 'bin' / 'java'
            if java_bin.is_file():
                return java_bin
    except Exception:
        pass
    return None


def find_java():
    """Busca un ejecutable de Java en rutas candidatas y directorios extraídos."""
    for p in JAVA_CANDIDATES:
        if p.is_file():
            return p
    # Buscar en directorios padre comunes (después de extraer tar.gz)
    search_roots = [Path('/home/container'), Path('/home'), Path('./'), Path.home()]
    for root in search_roots:
        java = _scan_for_java(root)
        if java:
            return java
    return None


def extract_jre_tar():
    """Si hay un jre*.tar.gz y no hay Java, lo descompone automáticamente."""
    java = find_java()
    if java:
        print(f'Java encontrado: {java}', flush=True)
        return java
    for tar_path in JRE_TAR_CANDIDATES:
        if tar_path.is_file():
            dest = tar_path.parent
            print(f'Descomprimiendo {tar_path} en {dest}...', flush=True)
            try:
                with tarfile.open(tar_path, 'r:gz') as tf:
                    tf.extractall(path=dest, filter='data')
                java = find_java()
                if java:
                    print(f'Java instalado desde portable: {java}', flush=True)
                    return java
            except Exception as exc:
                print(f'WARNING: No se pudo descomprimir {tar_path}: {exc}', flush=True)
    print('WARNING: No se encontró Java portable; NewPipe no estará disponible', flush=True)
    return None


def find_bridge():
    """Busca bridge.jar en las rutas candidatas."""
    for p in BRIDGE_CANDIDATES:
        if p.is_file():
            return p
    return None


def find_lib_dir():
    """Busca el directorio lib/ de NewPipe."""
    for p in LIB_DIR_CANDIDATES:
        if p.is_dir():
            return p
    return None


def ensure_java():
    java = find_java()
    if java:
        print(f'Java encontrado: {java}', flush=True)
        os.environ['MUSICVAULT_NEWPIPE_JAVA'] = str(java)
        return True
    java = extract_jre_tar()
    if java:
        os.environ['MUSICVAULT_NEWPIPE_JAVA'] = str(java)
        return True
    print('WARNING: NewPipe no estará disponible sin Java', flush=True)
    return False


def ensure_newpipe_bridge():
    bridge = find_bridge()
    lib_dir = find_lib_dir()
    if bridge and lib_dir:
        jars = [f for f in lib_dir.iterdir() if f.suffix == '.jar']
        print(f'NewPipe bridge OK: {bridge} ({len(jars)} jars)', flush=True)
        return True
    b_path = str(bridge) if bridge else '(no bridge.jar)'
    print(f'WARNING: NewPipe bridge no disponible en {b_path}; NewPipe no estará disponible', flush=True)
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
    bridge = find_bridge()
    if bridge:
        os.environ['MUSICVAULT_NEWPIPE_DIR'] = str(bridge.parent)
    ensure_newpipe_bridge()
    with WarpProxy():
        os.environ['MUSICVAULT_MEDIA_PROXY'] = PROXY
        os.environ['MUSICVAULT_HTTP_PROXY'] = PROXY
        from musicvault_discord.bot import main
        main()
