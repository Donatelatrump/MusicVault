FROM python:3.12-slim

ARG CACHE_BUST=9

RUN apt-get update && apt-get install -y --no-install-recommends \
    ffmpeg \
    git \
    curl \
    openjdk-21-jdk-headless \
    wget \
    unzip \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app

# NewPipeExtractor runtime: Java bridge + dependency jars
RUN mkdir -p linux/runtime/newpipe/lib
RUN wget -q https://jitpack.io/com/github/teamnewpipe/newpipeextractor/v0.27.2/newpipeextractor-v0.27.2.jar -O linux/runtime/newpipe/lib/newpipeextractor.jar || \
    wget -q https://jitpack.io/com/github/teamnewpipe/newpipeextractor/0.27.2/newpipeextractor-0.27.2.jar -O linux/runtime/newpipe/lib/newpipeextractor.jar
RUN wget -q https://jitpack.io/com/github/TeamNewPipe/nanojson/e9d656ddb49a412a5a0a5d5ef20ca7ef09549996/nanojson-e9d656ddb49a412a5a0a5d5ef20ca7ef09549996.jar -O linux/runtime/newpipe/lib/nanojson.jar
RUN wget -q https://repo.maven.apache.org/maven2/org/jsoup/jsoup/1.22.2/jsoup-1.22.2.jar -O linux/runtime/newpipe/lib/jsoup.jar
RUN wget -q https://repo.maven.apache.org/maven2/org/mozilla/rhino/1.8.1/rhino-1.8.1.jar -O linux/runtime/newpipe/lib/rhino.jar
RUN wget -q https://repo.maven.apache.org/maven2/com/google/protobuf/protobuf-javalite/4.35.1/protobuf-javalite-4.35.1.jar -O linux/runtime/newpipe/lib/protobuf-javalite.jar
RUN wget -q https://repo.maven.apache.org/maven2/com/google/code/findbugs/jsr305/3.0.2/jsr305-3.0.2.jar -O linux/runtime/newpipe/lib/jsr305.jar
RUN wget -q https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-stdlib/2.0.20/kotlin-stdlib-2.0.20.jar -O linux/runtime/newpipe/lib/kotlin-stdlib.jar
COPY linux/packaging/newpipe/MusicVaultNewPipe.java linux/runtime/newpipe/
RUN cd linux/runtime/newpipe && \
    javac -cp "lib/*" -d . MusicVaultNewPipe.java && \
    jar cf bridge.jar MusicVaultNewPipe*.class && \
    rm -f MusicVaultNewPipe*.class

COPY discord-bot/pyproject.toml discord-bot/requirements.txt ./
RUN pip install --no-cache-dir -r requirements.txt

COPY discord-bot/ ./
COPY linux/ ./linux/

ENV PYTHONUNBUFFERED=1
ENV MUSICVAULT_BOT_DATA_DIR=/data
ENV MUSICVAULT_FFMPEG=/usr/bin/ffmpeg

CMD ["sh", "docker-entrypoint.sh"]
