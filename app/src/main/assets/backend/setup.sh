#!/data/data/com.termux/files/usr/bin/bash
set -e

MARKER="$HOME/.clim_setup_done"

if [ ! -f "$MARKER" ]; then
    echo "[Gemini CLIM] İlk quraşdırma başlayır..."
    
    # Paket siyahısını yenilə və yalnız Node.js LTS qur
    pkg update -y -o Dpkg::Options::="--force-confnew"
    pkg install -y nodejs-lts
    
    # Rəsmi Gemini CLI quraşdır
    npm install -g @google/gemini-cli
    
    # Yaddaşa qənaət üçün keşləri təmizlə
    apt clean
    npm cache clean --force
    
    touch "$MARKER"
    echo "[Gemini CLIM] Quraşdırma tamamlandı!"
fi

# Körpü serverini başlat
echo "[Gemini CLIM] Bridge server işə düşür..."
node "$HOME/clim-backend/bridge.js"
