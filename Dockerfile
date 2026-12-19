FROM python:3.12-slim

RUN apt-get update && apt-get install -y --no-install-recommends \
    ffmpeg \
    git \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app

COPY discord-bot/pyproject.toml discord-bot/requirements.txt ./
RUN pip install --no-cache-dir -r requirements.txt

COPY discord-bot/ ./
COPY linux/ ./linux/

# Force fresh layer - media.py fix
RUN touch /app/media_fix_marker

ENV PYTHONUNBUFFERED=1
ENV MUSICVAULT_BOT_DATA_DIR=/data
ENV MUSICVAULT_FFMPEG=/usr/bin/ffmpeg

CMD ["python", "main.py"]
