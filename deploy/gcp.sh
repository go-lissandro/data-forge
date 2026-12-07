#!/usr/bin/env bash
# Cria uma VM e2-micro no Google Cloud (Free Tier) rodando o Data Forge.
# Rode no Cloud Shell (console.cloud.google.com, ícone >_ no topo):
#
#   bash <(curl -fsSL https://raw.githubusercontent.com/go-lissandro/data-forge/main/deploy/gcp.sh)
#
# Variáveis opcionais: ZONE (padrão us-east1-b), NAME (padrão data-forge),
# OPEN_PANEL=1 para abrir o painel na internet (porta 8080). Sem isso, o painel só é acessível
# por túnel SSH, porque ele não tem login.
#
# Para ficar no Free Tier: e2-micro, região us-east1/us-central1/us-west1, disco pd-standard de
# até 30 GB. Este script já usa esses valores.
set -euo pipefail

PROJECT=${PROJECT:-$(gcloud config get-value project 2>/dev/null)}
ZONE=${ZONE:-us-east1-b}
NAME=${NAME:-data-forge}
if [ -z "$PROJECT" ]; then
  echo "Nenhum projeto selecionado. Rode: gcloud config set project SEU_PROJETO" >&2
  exit 1
fi
case "$ZONE" in
  us-east1-*|us-central1-*|us-west1-*) ;;
  *) echo "Aviso: $ZONE não está nas regiões do Free Tier (us-east1, us-central1, us-west1)." >&2 ;;
esac

echo "Projeto: $PROJECT · zona: $ZONE · VM: $NAME"
gcloud services enable compute.googleapis.com --project "$PROJECT"

STARTUP=$(mktemp)
cat > "$STARTUP" <<'SCRIPT'
#!/bin/bash
# Roda como root a cada boot da VM. Idempotente.
set -e
# 1 GB de RAM é pouco para compilar e rodar Java: 2 GB de swap
if [ ! -f /swapfile ]; then
  fallocate -l 2G /swapfile && chmod 600 /swapfile && mkswap /swapfile
  echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi
swapon -a || true

if ! command -v docker >/dev/null || ! command -v git >/dev/null; then
  apt-get update && apt-get install -y docker.io git
fi

mkdir -p /opt/dataforge
if [ ! -f /opt/dataforge/.env ]; then
  printf 'TELEGRAM_BOT_TOKEN=\nTELEGRAM_CHAT_ID=\nDATAFORGE_PUBLIC_URL=\n' > /opt/dataforge/.env
fi
chmod 600 /opt/dataforge/.env

cat > /usr/local/bin/dataforge-restart <<'EOS'
#!/bin/bash
# Recria o container (relê o /opt/dataforge/.env).
set -e
docker rm -f data-forge >/dev/null 2>&1 || true
docker run -d --name data-forge --restart unless-stopped --memory 640m \
  -p 8080:8080 -v dataforge-data:/app/data --env-file /opt/dataforge/.env data-forge
echo "Data Forge reiniciado. Logs: sudo docker logs -f data-forge"
EOS
cat > /usr/local/bin/dataforge-update <<'EOS'
#!/bin/bash
# Baixa a versão mais nova do GitHub, recompila e reinicia.
set -e
git -C /opt/dataforge/src pull --ff-only
docker build -t data-forge /opt/dataforge/src
dataforge-restart
EOS
chmod +x /usr/local/bin/dataforge-restart /usr/local/bin/dataforge-update

if [ ! -d /opt/dataforge/src ]; then
  git clone --depth 1 https://github.com/go-lissandro/data-forge /opt/dataforge/src
fi
if ! docker image inspect data-forge >/dev/null 2>&1; then
  docker build -t data-forge /opt/dataforge/src
fi
if ! docker ps --format '{{.Names}}' | grep -qx data-forge; then
  dataforge-restart
fi
SCRIPT

if gcloud compute instances describe "$NAME" --zone "$ZONE" --project "$PROJECT" >/dev/null 2>&1; then
  echo "A VM $NAME já existe; atualizando só o script de inicialização."
  gcloud compute instances add-metadata "$NAME" --zone "$ZONE" --project "$PROJECT" \
    --metadata-from-file startup-script="$STARTUP"
else
  gcloud compute instances create "$NAME" --project "$PROJECT" --zone "$ZONE" \
    --machine-type e2-micro \
    --boot-disk-size 30GB --boot-disk-type pd-standard \
    --image-family debian-12 --image-project debian-cloud \
    --tags data-forge \
    --metadata-from-file startup-script="$STARTUP"
fi
rm -f "$STARTUP"

if [ "${OPEN_PANEL:-0}" = "1" ]; then
  gcloud compute firewall-rules describe data-forge-8080 --project "$PROJECT" >/dev/null 2>&1 || \
    gcloud compute firewall-rules create data-forge-8080 --project "$PROJECT" \
      --allow tcp:8080 --target-tags data-forge --description "Painel do Data Forge"
  IP=$(gcloud compute instances describe "$NAME" --zone "$ZONE" --project "$PROJECT" \
    --format 'value(networkInterfaces[0].accessConfigs[0].natIP)')
  echo "Painel (depois de ~10 min): http://$IP:8080"
fi

cat <<MSG

Pronto. A VM leva uns 10 minutos para instalar e compilar na primeira vez.

1) Coloque o token e o chat id do Telegram:
   gcloud compute ssh $NAME --zone $ZONE -- sudo nano /opt/dataforge/.env
   e depois, na VM:  sudo dataforge-restart

2) Ver o painel sem abrir porta (túnel SSH), e abrir http://localhost:8080 no "Web Preview" do Cloud Shell:
   gcloud compute ssh $NAME --zone $ZONE -- -L 8080:localhost:8080 -N

3) Logs:        gcloud compute ssh $NAME --zone $ZONE -- sudo docker logs -f data-forge
   Atualizar:   gcloud compute ssh $NAME --zone $ZONE -- sudo dataforge-update
MSG
