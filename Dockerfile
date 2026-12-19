FROM python:3.12-slim

ARG CACHE_BUST=2

RUN apt-get update && apt-get install -y --no-install-recommends \
    ffmpeg \
    git \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app

COPY discord-bot/pyproject.toml discord-bot/requirements.txt ./
RUN pip install --no-cache-dir -r requirements.txt

COPY discord-bot/ ./
COPY linux/ ./linux/

# Debug: verify media.py has the function
RUN grep -n "ffmpeg_output_options" /app/musicvault_discord/media.py

ENV PYTHONUNBUFFERED=1
ENV MUSICVAULT_BOT_DATA_DIR=/data
ENV MUSICVAULT_FFMPEG=/usr/bin/ffmpeg

CMD ["python", "main.py"]
