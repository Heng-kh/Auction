# Free Cloud Hosting Guide (`JavaEcommerce`)

This guide walks through deploying `JavaEcommerce` for **$0/month** using a multi-stage Docker container (**Render** or **Koyeb**) backed by a free managed MySQL database (**TiDB Cloud Serverless** or **Aiven Free MySQL**), or sharing your local instance immediately with **Cloudflare Tunnel**.

> **Important Free-Tier Notes**
> - **Cold Starts / RAM**: Render's free tier sleeps after 15 minutes of inactivity (~30–50s wake-up on the next request). Koyeb's free nano instance stays warm with 512 MB RAM. The `Dockerfile` and `prod` profile are pre-tuned for 512 MB containers (`-XX:MaxRAMPercentage=70.0`, HikariCP pool size `5`).
> - **Ephemeral Disk**: Free PaaS containers reset local disk on restarts/redeploys. Seeded products use JAR-bundled `/images/*.svg` assets; for new products added online, use **external Image URLs** in the Admin Product Form so images persist across redeploys.
> - **Demo Credentials**: Auto-seeding creates `admin` / `admin123`, `customer1` / `customer123`, and `customer2` / `customer123` on first boot. Always set a strong `JWT_SECRET` in your cloud environment variables.

---

## 1. Push the Project to GitHub

`.gitignore` is already configured to exclude `target/`, `uploads/`, `.env`, IDE folders, and logs.

```bash
cd c:\JavaEcommerce
git init
git add .
git commit -m "Prepare JavaEcommerce for Docker and cloud hosting"
git branch -M main
git remote add origin https://github.com/<your-username>/<your-repo>.git
git push -u origin main
```

---

## 2. Create a Free Managed MySQL Database

Choose **one** of the following MySQL-compatible cloud providers. Both provide TLS-encrypted connections (`sslMode=REQUIRED`).

### Option A: TiDB Cloud Serverless (Zero Credit Card Required)
1. Sign up at [tidbcloud.com](https://tidbcloud.com/) and create a **Serverless** cluster (free tier).
2. In the cluster overview, click **Connect** → select **Java (JDBC)** and generate/copy your password.
3. Note your host, port (`4000`), username, and password, and construct `DB_URL`:

```text
jdbc:mysql://<tidb-host>:4000/ecommerce_db?createDatabaseIfNotExist=true&sslMode=REQUIRED&serverTimezone=Asia/Ho_Chi_Minh
```

### Option B: Aiven Free MySQL
1. Sign up at [aiven.io](https://aiven.io/) and create a **Free** MySQL service.
2. From the service **Overview** tab, copy the **Host**, **Port** (e.g., `12345`), **User** (`avnadmin`), and **Password**.
3. Construct `DB_URL`:

```text
jdbc:mysql://<aiven-host>:<aiven-port>/defaultdb?sslMode=REQUIRED&serverTimezone=Asia/Ho_Chi_Minh
```
*(Or use your preferred database name with `createDatabaseIfNotExist=true` if permitted by your Aiven plan.)*

---

## 3. Deploy the Application

### Option A: Render (Blueprint `render.yaml` or Docker Web Service)

#### Using `render.yaml` Blueprint (Recommended)
1. Sign in at [render.com](https://render.com/) and click **New +** → **Blueprint**.
2. Connect your GitHub repository. Render automatically detects `render.yaml` (`runtime: docker`, `plan: free`, `healthCheckPath: /actuator/health`, `JWT_SECRET` auto-generated).
3. When prompted for the `sync: false` environment variables, enter:
   - `DB_URL`: Your TiDB Cloud or Aiven JDBC URL from Step 2
   - `DB_USERNAME`: Your database username
   - `DB_PASSWORD`: Your database password
4. Click **Apply** and wait for the Docker build and initial Spring Boot startup to complete.

#### Using Manual Docker Web Service
1. Click **New +** → **Web Service** → select your GitHub repository.
2. Set **Language / Runtime** to **Docker** and **Instance Type** to **Free**.
3. Set **Health Check Path** to `/actuator/health`.
4. Add Environment Variables:
   - `SPRING_PROFILES_ACTIVE` = `prod`
   - `TZ` = `Asia/Ho_Chi_Minh`
   - `DB_URL` = `<your-jdbc-url>`
   - `DB_USERNAME` = `<your-db-username>`
   - `DB_PASSWORD` = `<your-db-password>`
   - `JWT_SECRET` = `<random-64-char-secret>`
5. Click **Create Web Service**.

---

### Option B: Koyeb (Docker Web Service)
1. Sign in at [koyeb.com](https://www.koyeb.com/) and click **Create Service** → **Web Service**.
2. Choose **GitHub** and select your repository.
3. Under **Builder**, select **Dockerfile** (defaults to `/Dockerfile` on port `8080`).
4. Select the **Free** (`Nano`) instance.
5. Under **Environment variables**, add:
   - `SPRING_PROFILES_ACTIVE` = `prod`
   - `TZ` = `Asia/Ho_Chi_Minh`
   - `DB_URL` = `<your-jdbc-url>`
   - `DB_USERNAME` = `<your-db-username>`
   - `DB_PASSWORD` = `<your-db-password>`
   - `JWT_SECRET` = `<random-64-char-secret>`
6. Under **Health checks**, set HTTP path to `/actuator/health` on port `8080`.
7. Click **Deploy**.

---

## 4. Instant Local Sharing Alternative (Cloudflare Tunnel)

If you want to share your locally running app (connected to Laragon MySQL) over HTTPS without pushing or provisioning cloud resources:

1. Start `JavaEcommerce` locally on port `8080`.
2. Install `cloudflared` and run:

```bash
cloudflared tunnel --url http://localhost:8080
```

Cloudflare prints a temporary `https://<random>.trycloudflare.com` URL that proxies both HTTP and WebSocket (`wss://`) traffic directly to your local machine.

---

## 5. Post-Deploy Verification

Once deployed at `https://<your-domain>`:

1. **Health Check**:
   - Open `https://<your-domain>/actuator/health` → should return HTTP `200` with `{"status":"UP"}`.
2. **HTTPS Storefront**:
   - Open `https://<your-domain>/` → verify products and `/images/*.svg` assets load over HTTPS without mixed-content warnings.
3. **Live Auctions (`wss://`)**:
   - Open `https://<your-domain>/auctions/1` → confirm the WebSocket indicator connects cleanly over `wss://`.
4. **Admin Dashboard**:
   - Log in at `https://<your-domain>/login` (`admin` / `admin123`) and open `https://<your-domain>/admin/dashboard`.
5. **Swagger UI & Postman**:
   - Open `https://<your-domain>/swagger-ui.html` to verify API docs.
   - In Postman, import `postman/ECommerce-API.postman_collection.json` (or download it from `/admin/api-management/postman`) and set the collection variable `baseUrl` to `https://<your-domain>`.
