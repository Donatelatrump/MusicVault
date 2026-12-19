#!/bin/bash
cd /home/donatelatrump/Desktop/MusicVault/discord-bot
source .venv/bin/activate

LOG_FILE="bot.log"
rm -f "$LOG_FILE"

echo "Iniciando MusicVault Discord Bot..."
echo "Log: $LOG_FILE"
echo ""

konsole --title "MusicVault Discord Bot" --hold -e bash -c "
    tail -f '$LOG_FILE' &
    python main.py 2>&1 | tee -a '$LOG_FILE'
"