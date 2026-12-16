# Deploy na Hetzner (CX23, €5,99/mês com IPv4, preço de nov/2026)

Arquivos usados: `docker-compose.prod.yml` e `deploy/prod/init-db.sql`.
Comandos marcados **[PC]** rodam no Git Bash do seu PC; **[VPS]** rodam no servidor via SSH.

---

## 1. Conta

1. Crie a conta em https://accounts.hetzner.com/signUp.
2. A Hetzner pode pedir **verificação de identidade** (foto do documento) ou um
   pagamento de teste. É normal; espere a aprovação (horas a 1 dia).
3. Depois de aprovado, entre em https://console.hetzner.cloud e crie um projeto `jansen-bot`.

## 2. Chave SSH [PC]

```bash
ssh-keygen -t ed25519 -C jansen-vps -f ~/.ssh/hetzner_jansen
cat ~/.ssh/hetzner_jansen.pub   # copie a linha inteira
```

## 3. Firewall (no console)

**Firewalls → Create Firewall** → nome `so-ssh`:
- Inbound: deixe **só a regra TCP 22** (SSH). Apague a de ICMP se quiser.
- Outbound: deixe vazio (tudo liberado — o bot precisa falar com WhatsApp, Groq e Google).

## 4. Criar o servidor

**Servers → Add Server**:

| Campo | Valor | Por quê |
|---|---|---|
| Location | Nuremberg, Falkenstein ou Helsinki | a linha CX só existe na Europa; a latência não importa para o bot |
| Image | Ubuntu 24.04 | |
| Type | **Shared vCPU → x86 → CX23** (2 vCPU, 4 GB) | o plano barato. Se estiver esgotado, troque de Location |
| Networking | **IPv4 ligado** (+€0,50) e IPv6 | WhatsApp/Groq/Google via IPv6 dentro do Docker dá dor de cabeça |
| SSH keys | cole a chave `.pub` do passo 2 | com chave, a Hetzner desliga login por senha do root |
| Firewalls | `so-ssh` | |
| Backups | desligado | +20% no preço; o backup que importa é o do banco (passo 9) |

Confira o **preço mensal no rodapé** antes de clicar em *Create & Buy now*.
Anote o IPv4 do servidor.

## 5. Preparar a VPS [VPS]

```bash
ssh -i ~/.ssh/hetzner_jansen root@IP_DA_VPS
```

```bash
apt update && apt upgrade -y

# Swap de 1 GB (folga caso a memória aperte)
fallocate -l 1G /swapfile && chmod 600 /swapfile && mkswap /swapfile && swapon /swapfile
echo '/swapfile none swap sw 0 0' >> /etc/fstab

# Fuso horário (logs no horário de Brasília)
timedatectl set-timezone America/Sao_Paulo

# Docker
curl -fsSL https://get.docker.com | sh

mkdir -p ~/jansen-bot/deploy/prod
exit
```

## 6. Gerar a imagem do bot e copiar arquivos [PC]

Na pasta do projeto, **com o stack do PC ainda ligado**:

```bash
docker compose build jansen-bot
docker save jansen-bot:latest -o jansen-bot.tar

# Backup do banco do bot (dados de votação etc.)
docker compose exec postgres-bot pg_dump -U jansenbot -d jansenbot -f /tmp/bot.sql
docker compose cp postgres-bot:/tmp/bot.sql ./bot.sql

# Envio
VPS=root@IP_DA_VPS
KEY=~/.ssh/hetzner_jansen
scp -i $KEY jansen-bot.tar docker-compose.prod.yml .env bot.sql $VPS:~/jansen-bot/
scp -i $KEY deploy/prod/init-db.sql $VPS:~/jansen-bot/deploy/prod/
scp -i $KEY -r credentials $VPS:~/jansen-bot/
```

`jansen-bot.tar` e `bot.sql` já estão no `.gitignore`. Apague do PC depois que subir.

## 7. Subir na VPS [VPS]

```bash
cd ~/jansen-bot
chmod 600 .env
docker load -i jansen-bot.tar
alias dc='docker compose -f docker-compose.prod.yml'
echo "alias dc='docker compose -f ~/jansen-bot/docker-compose.prod.yml'" >> ~/.bashrc

# 1º só o banco, para restaurar o backup antes do Flyway rodar
dc up -d postgres-bot
dc cp bot.sql postgres-bot:/tmp/bot.sql
dc exec postgres-bot psql -U jansenbot -d jansenbot -f /tmp/bot.sql

# Agora o resto
dc up -d
dc ps
curl http://localhost:8080/api/webhook/health
```

## 8. Trocar o WhatsApp do PC para a VPS

### 8.1 Desligar o PC [PC]

Antes de conectar na VPS — senão os dois bots respondem e os lembretes saem em dobro:

```bash
docker compose down
```

### 8.2 Conectar pela VPS (túnel SSH) [PC]

```bash
ssh -i ~/.ssh/hetzner_jansen -L 8081:localhost:8081 root@IP_DA_VPS
```

Com esse terminal aberto, no navegador do PC:

1. Abra http://localhost:8081/manager e entre com a `EVOLUTION_API_KEY`.
2. Crie a instância `jansen-banda` (integração **Baileys**) e escaneie o QR Code.
   No celular, em *Aparelhos conectados*, desconecte a sessão antiga do PC.
3. Configure o webhook (outro terminal do PC, túnel aberto):

```bash
curl -X POST http://localhost:8081/webhook/set/jansen-banda \
  -H "apikey: SUA_EVOLUTION_API_KEY" \
  -H "Content-Type: application/json" \
  -d '{"webhook":{"enabled":true,"url":"http://jansen-bot:8080/api/webhook/evolution","webhookByEvents":false,"events":["MESSAGES_UPSERT"]}}'
```

4. Mande uma mensagem no grupo e acompanhe: `dc logs -f jansen-bot` [VPS].

## 9. Backup diário do banco [VPS]

```bash
mkdir -p ~/backups
crontab -e
```

Adicione a linha (roda às 3h, guarda 14 dias):

```
0 3 * * * docker compose -f ~/jansen-bot/docker-compose.prod.yml exec -T postgres-bot pg_dumpall -U jansenbot | gzip > ~/backups/db-$(date +\%F).sql.gz && find ~/backups -name 'db-*.sql.gz' -mtime +14 -delete
```

De vez em quando, puxe um backup para o PC: `scp -i ~/.ssh/hetzner_jansen root@IP_DA_VPS:~/backups/* ./backups/`.

## 10. Monitorar

```bash
dc ps                              # todos "Up"?
docker stats --no-stream           # memória por container
free -h
dc logs --tail 100 evolution-api
```

## Atualizar o bot depois

[PC]
```bash
docker compose build jansen-bot && docker save jansen-bot:latest -o jansen-bot.tar
scp -i ~/.ssh/hetzner_jansen jansen-bot.tar root@IP_DA_VPS:~/jansen-bot/
```
[VPS]
```bash
cd ~/jansen-bot && docker load -i jansen-bot.tar && dc up -d jansen-bot
```
