FROM python:3.12-slim

RUN apt-get update && apt-get install -y --no-install-recommends \
    ffmpeg \
    git \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app

COPY pyproject.toml requirements.txt ./
RUN pip install --no-cache-dir -r requirements.txt

COPY . .

ENV PYTHONUNBUFFERED=1
ENV MUSICVAULT_BOT_DATA_DIR=/data
ENV MUSICVAULT_FFMPEG=/usr/bin/ffmpeg

CMD ["python", "main.py"]