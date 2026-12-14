# Deploying a 12-container system

Be realistic: this stack (8 Java apps, PostgreSQL, Kafka, Zipkin, nginx) needs about **4 GB of RAM**, so most free tiers cannot run it. Prices and free plans change often: check them before choosing.

## Option A: one Linux server (VPS) with Docker Compose (recommended)
1. Create an Ubuntu server with at least 4 GB RAM (8 GB is comfortable) and install Docker.
2. ```bash
   git clone https://github.com/YOUR-USERNAME/foodhub.git && cd foodhub
   cp .env.example .env && nano .env      # new DB_PASSWORD, JWT_SECRET, INTERNAL_TOKEN, ADMIN_PASSWORD
   docker compose up -d --build
   docker compose ps                      # wait until everything is healthy
   scripts/smoke-test.sh http://localhost:8080
   ```
3. Change the frontend port mapping in `docker-compose.yml` from `"3000:80"` to `"80:80"`, and **remove the published ports** of `api-gateway` (8080), `discovery-server` (8761) and `zipkin` (9411), or protect them with the firewall. Only the frontend should be public.
4. HTTPS: point a domain at the server and put Caddy or Cloudflare in front. Never serve a login page over plain HTTP.
5. Set `SEED_DEMO_DATA=true` for a demo site (demo owner `owner@food.com` / `Owner@12345`; change or remove that account for a public demo).
6. Backups: `docker compose exec postgres pg_dumpall -U food > backup.sql` on a schedule, and test a restore once.

## Option B: show it without hosting everything
If a server is not an option, a good README with an architecture diagram, 4-5 screenshots (app, Eureka, Zipkin trace, smoke-test output) and a 2-minute screen recording of `docker compose up` plus the order flow is a respectable substitute. Say clearly in the README that it runs locally with Docker Compose.

## Checklist before sharing a link
- [ ] Secrets are new and long; `.env` is not in Git
- [ ] Only the frontend (80/443) is reachable from the internet
- [ ] You can register, order, pay and cancel from your phone over HTTPS
- [ ] `scripts/smoke-test.sh` passes against the server
- [ ] README has the live link (or the recording), the diagram and screenshots
