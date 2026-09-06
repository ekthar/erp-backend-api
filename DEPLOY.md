# Deploying the ERP + console on free tiers (team preview)

Goal: a URL your teammates can open, with the console talking to a real API and
database. Everything below fits permanent free tiers; the only trade-off is that
free app instances sleep after ~15 minutes idle, so the first request takes
~30–60 s to wake.

| Piece     | Service (free tier)      | Notes                                    |
|-----------|--------------------------|------------------------------------------|
| Console   | Vercel or Netlify        | static build of `frontend/`              |
| API       | Render or Koyeb          | Docker deploy from the repo `Dockerfile` |
| Postgres  | Neon                     | Flyway migrates it on API boot           |
| Redis     | Upstash                  | permission cache + outbox relay          |

## 1. Push this branch

```bash
git push -u origin ui/monochrome-apple        # or merge to main first
```

## 2. Postgres — Neon (free)

1. Create a project at neon.tech; copy the pooled connection string.
2. Convert it to JDBC form for the API:
   `jdbc:postgresql://<host>/<db>?sslmode=require` (user/password go in their own
   variables — see step 3).

## 3. Redis — Upstash (free)

Create a Redis database; note the host, port (6379) and password, and enable TLS.

## 4. API — Render (free web service)

1. New → Web Service → connect the GitHub repo.
2. Runtime **Docker** (the repo root `Dockerfile` builds the jar inside the image).
3. Environment variables:

| Key                      | Value                                                        |
|--------------------------|--------------------------------------------------------------|
| `DATABASE_URL`           | `jdbc:postgresql://<neon-host>/<db>?sslmode=require`         |
| `DATABASE_USERNAME`      | Neon user                                                    |
| `DATABASE_PASSWORD`      | Neon password                                                |
| `JWT_SECRET`             | long random string (`openssl rand -base64 48`)               |
| `SPRING_DATA_REDIS_HOST` | Upstash host                                                 |
| `SPRING_DATA_REDIS_PORT` | `6379`                                                       |
| `SPRING_DATA_REDIS_PASSWORD` | Upstash token                                            |
| `SPRING_DATA_REDIS_SSL`  | `true` (Upstash requires TLS)                                |
| `CORS_ALLOWED_ORIGINS`   | your console URL from step 5 (comma-separated, no trailing /) |

Flyway applies all migrations on first boot. Check the Render logs for
`Started ErpBackendApplication`.

> Koyeb alternative: same Dockerfile, same variables. Fly free tier no longer
> covers a VM of this size.

> Licensing: leave `LICENSE_ISSUANCE_ENABLED=false` for the shared preview (do
> not put signing keys on free hosting). The Licenses screen still shows the
> current plan; validation needs `LICENSE_SIGNING_PUBLIC_KEY` if you want it.

## 5. Console — Vercel (free)

1. New Project → import the repo.
2. Root Directory: `frontend` — framework Vite is auto-detected.
3. Environment variable: `VITE_API_URL=https://<your-api>.onrender.com`
4. Deploy. Then add the console URL to the API's `CORS_ALLOWED_ORIGINS` and
   redeploy the API.

Deep links work out of the box (`frontend/vercel.json` falls non-file routes
back to `index.html`).

## 6. Team access

Share the Vercel URL. Logins are the seeded backend accounts
(`superadmin` / `orgadmin`) — reset a password for the preview by updating the
bcrypt `password_hash` on the Neon console:

```sql
UPDATE users SET password_hash = '<bcrypt hash>' WHERE username = 'superadmin';
```

(Do not reuse any personal password for shared preview accounts.)

## Cost & limits reality check

- Render free: 750 instance-hours/month, sleeps after 15 min idle; Neon free:
  ~0.5 GB storage; Upstash free: 10k commands/day — fine for a handful of
  reviewers clicking around, not for load.
- The API on a sleeping instance returns a connection error for ~30–60 s while
  it wakes; refresh once.
- Everything is reversible: delete the Render/Vercel/Neon/Upstash projects when
  the preview window is over; nothing in the repo hardcodes any of it except
  the `CORS_ALLOWED_ORIGINS` env you set in the dashboard.
