# Krikbuzz Live

Krikbuzz Live is a cricket match centre for an always-running five-over demo. Follow the score and commentary, predict runs in the next over, chat with other fans, and ask questions about recorded statistics.

## Deploy on Railway

Use the repository root as the app service directory. The root Dockerfile packages React into Spring Boot. Leave the build and start command overrides empty. Spring reads Railway's PORT. Set the health check path to `/api/health` and keep sleeping disabled for continuous simulation.

Add PostgreSQL in the same environment. For a service named `Postgres`, put these references in the **app** service variables. Adjust the name if needed.

```dotenv
DB_URL=jdbc:postgresql://${{Postgres.PGHOST}}:${{Postgres.PGPORT}}/${{Postgres.PGDATABASE}}
DB_USER=${{Postgres.PGUSER}}
DB_PASSWORD=${{Postgres.PGPASSWORD}}
REDIS_ENABLED=false
SIMULATION_ENABLED=true
```

Set JWT_SECRET to a new random secret of at least 32 bytes, and set ADMIN_EMAIL and ADMIN_PASSWORD before first startup. Configure AI_URL, AI_MODEL and AI_API_KEY for Gemini, plus VAPID_PUBLIC_KEY, VAPID_PRIVATE_KEY and VAPID_SUBJECT for push as described below. Use Railway variables for secrets. Start with one app replica. Generate a public domain for the app and test the home page, `/api/health` and live score updates in a private window. The cloud database starts empty.

## Start with Docker Compose

1. Install Docker with Compose v2. Copy `.env.example` to `.env` and replace the database password, JWT secret, and admin password. Use a random JWT secret of at least 32 bytes. Keep `.env` private.
2. For provider-backed AI, set `AI_URL` to the provider's HTTPS OpenAI-compatible chat completions URL, `AI_MODEL` to an available model, and `AI_API_KEY` to your key. The local defaults work without an external account.
3. Run `docker compose up --build -d`. Open [Krikbuzz Live](http://localhost:8080), or use the configured `WEB_PORT`. Check [API health](http://localhost:8080/api/health) and run `docker compose logs -f api` to see startup output.
4. Stop with `docker compose down`. The PostgreSQL volume preserves accounts and match history across restarts.

### Local test logins

Create a fan account with the sign-up form. For a disposable local demo you can use `fan@example.test`, name `Test Fan`, and password `FanDemo123!`. Run sign-up once, then use the same credentials to sign in. The admin login is the `ADMIN_EMAIL` and `ADMIN_PASSWORD` you set before first startup. The admin gets a **Simulate delivery** button. Seed settings create an admin once. Changing `.env` after that does not rotate the stored password.

### Run components directly

With Java 17, Maven, Node.js 22, and PostgreSQL installed, create the `krikbuzz` database. Export `DB_URL`, `DB_USER`, `DB_PASSWORD` and `JWT_SECRET` in the backend shell. Export the other variables as needed. In PowerShell use `$env:VARIABLE = 'value'`; running Maven directly does not load the Compose `.env` file.

```sh
cd backend
mvn spring-boot:run
```

In a second terminal:

```sh
cd frontend
npm ci
npm run dev
```

Open the address Vite prints. The development proxy forwards API and WebSocket calls to port 8080. Set `VITE_BACKEND_PROXY` if the backend uses another address.

## Required API contract

Use `Authorization: Bearer <token>` for signed-in operations. Match IDs are strings. The demo's ID is `demo`.

| Method and path | Body or query | Response and access |
| --- | --- | --- |
| `GET /api/health` | | `{"status":"ok"}` |
| `POST /api/auth/signup` | `{email,password,name}` | `{token,user}`; new users get `fan` |
| `POST /api/auth/login` | `{email,password}` | `{token,user}` |
| `GET /api/matches` | | Array of matches with scoreboard and prediction target |
| `GET /api/matches/:id/balls?since=<seq>` | Exclusive sequence cursor | `{"balls":[...]}` in increasing order |
| `WS /ws?matchId=<id>&since=<seq>` | Exclusive sequence cursor | JSON deliveries with `type: "ball"` and integer `seq` |
| `POST /api/matches/:id/predictions` | `{innings,over,bucket}`, with `"0-5"`, `"6-10"`, or `"11+"` | Signed-in users; 201 accepted, 409 locked or duplicate |
| `GET /api/matches/:id/leaderboard` | | Array ordered by points descending |
| `POST /api/matches/:id/chat` | `{text}` | Signed-in users; 201 accepted, 422 abuse, 429 over the rate limit |
| `POST /api/matches/:id/ask` | `{question}` | `{"answer":"..."}` |
| `POST /api/matches/:id/simulate` | No body required | Admin only; commits and returns one delivery |

The UI also reads `GET /api/matches/:id/chat`, `GET /api/matches/:id/commentary`, and `GET /api/matches/:id/summaries` for recent history. WebSocket messages with `type` of `chat`, `commentary`, or `innings_summary` update those views. Predictions use one-based innings and overs. Overs on the scoreboard use cricket notation, so `1.4` is one over and four legal deliveries.

## Run the tests

```sh
mvn -f backend/pom.xml verify
cd frontend
npm ci
npm test
npm run build
```

The Java contract test runs the web server and opens 50 native WebSockets. It checks the exact REST routes, role restrictions, prediction locking and scoring, fan chat behavior, Q&A refusal, one-second fan-out, and ordered reconnect replay. It uses H2 in PostgreSQL compatibility mode locally. The GitHub Actions workflow runs the same contract against PostgreSQL 16. A separate Java test checks the AI gateway against a stub provider. The frontend tests cover prediction targets and delivery deduplication.

## Feature status

| Feature | Status |
| --- | --- |
| Authentication, simulator, scoreboard, replay, predictions, leaderboard and chat | Implemented |
| AI moderation, commentary and Ask the Match | Provider integration with a credential-free demo mode |
| Redis pub/sub and innings highlights | Implemented. Enable Redis in the environment to relay between instances |
| Offline scorecard and voice questions | Implemented. Offline mode shows the last cached score; voice requires browser speech recognition |
| Wicket push notifications | Opt-in Web Push for signed-in fans with VAPID keys configured |
| Public deployment | Compose configuration supplied. A public repository, HTTPS host, and submission are separate steps |

For a public demo, run the Compose stack on an always-on host with persistent storage. Put it behind an HTTPS reverse proxy that forwards WebSocket upgrades, preserves the original host, and sets `X-Forwarded-Proto: https`. Keep PostgreSQL, Redis and the internal API port private. Start with one API replica to initialize the database. After it is healthy, `docker compose up -d --scale api=2` enables the two-instance topology. Verify the public URL signed out, check that upgrades return 101, and keep the host running for the evaluation period.

## Wicket alerts and local setup

Sign-in survives refresh in the same tab until logout or token expiry (eight hours). After a reload, the signed-in user’s saved bucket is fetched from PostgreSQL via `GET /api/matches/demo/predictions?innings=1&over=2` using the current target. Each user can read their own pick.

The browser checks notification permission separately from push subscription availability. When notifications are allowed but background registration fails, the open signed-in tab uses the live score stream for local alerts. The scoreboard displays the active mode. If permission is blocked, change Notifications to Allow for the exact site and port, then reload.

1. For a fresh checkout, run `node backend/generate-push-keys.mjs` once from the repository root using Node 22. The script creates a private `backend/.push.properties` file and refuses to overwrite an existing pair. Keep the file out of Git and screenshots.
2. In STS, select the **krikbuzz** project, press **Alt+F5** to update Maven dependencies and refresh the project. Start the saved **Krikbuzz Live** run configuration with the backend directory as its working directory. Spring loads the local file on startup. For a deployed Compose stack, put the two VAPID values in the host's private `.env` and set `VAPID_SUBJECT` to a monitored `mailto:` address. Replicas need the same key pair.
3. Sign in on localhost or HTTPS in a browser with Web Push support. Choose **Enable wicket alerts** below the score and accept browser permission. Check that `POST /api/matches/demo/push` returns 204. After a new wicket, the service worker shows the batter and score. Click the notification to open the match. Alerts apply to that browser until you choose **Disable wicket alerts** or revoke permission. The browser needs access to its push service.
4. For the offline scorecard use `npm run build` and `npm run preview` in the frontend directory. Visit the preview once online, wait for a delivery, then try a normal reload offline. Development mode registers the push listener while leaving asset caching to production.

## Verify AI before the walkthrough

For STS you can use an ignored `backend/.ai.properties` file with `AI_URL=https://generativelanguage.googleapis.com/v1beta/openai/chat/completions`, `AI_MODEL=gemini-3.5-flash-lite` and `AI_API_KEY` on separate lines. Run from the backend directory. Environment variables override the file. Keep the key on the server and exclude private settings from source uploads.

Each new delivery requests fresh commentary after the database commits. At one delivery every 2.5 seconds, continuous simulation can make about 1,440 commentary requests per hour, plus questions, moderation and summaries. Provider quotas and pricing apply. To pause automatic deliveries set `SIMULATION_ENABLED=false` and restart. An admin can still simulate individual deliveries. The feed labels validated model output **AI commentary**. A rejected or unavailable draft gets a factual local call without that label. Existing historical rows keep their original text.

Ask one question about the current batting innings. Try “Abhi kitne run hue hain?”, “अब तक कितने छक्के लगे हैं?”, “Who hit the last boundary?”, “How many came off the last completed over?” or “How many runs has Arjun Rao scored?” Use the full displayed name for an individual batter. Responses are in English. Individual scores require at least one recorded delivery for that player. The last over means the last completed set of six legal deliveries. Dot counts use the simulator's DOT outcome and exclude wickets.

Run the opt-in live test from PowerShell in the project root with a configured `backend/.ai.properties`. It sends synthetic messages, questions and deliveries to the provider. The normal test suite uses isolated substitutes.

```powershell
$env:RUN_GEMINI_TESTS = 'true'
try {
    mvn -f backend/pom.xml "-Dtest=GeminiLiveTest" test
} finally {
    Remove-Item Env:RUN_GEMINI_TESTS
}
```

In STS, set `AI_URL`, `AI_MODEL`, and `AI_API_KEY` in the saved run configuration and restart. For example, an OpenAI-compatible provider can use a URL ending in `/v1/chat/completions`. With a provider configured, chat and supported questions send text to that provider, and delivery commentary sends simulated match data. Confirm requests in the provider's usage log. Exercise a benign chat message, a moderation case, “Who scored the most runs?”, and an unsupported prediction. Compare the answer with the database during the same innings.

```sql
SELECT batter, SUM(batter_runs) AS runs
FROM balls
WHERE innings = (SELECT MAX(innings) FROM balls)
GROUP BY batter ORDER BY runs DESC;
```

For a public deployment, repeat these checks in a private window. The local 50-client test measures the time from an admin simulation request to receipt by every listener over three consecutive deliveries. Internet latency and proxy capacity require separate testing on the deployed URL.

## AI usage log

| Where | How AI is used | Verification |
| --- | --- | --- |
| Project development | Codex generated and reviewed implementation, tests, and documentation from the provided brief | Review the code and practice the walkthrough before submission |
| Chat moderation | Labels submitted chat text as `ALLOW` or `BLOCK`; a built-in screen also checks common abuse | Contract test checks blocking and rate limiting; configure the provider to evaluate live classifications |
| Commentary and innings highlights | Writes a fresh call using the current delivery and prioritizes one of three stored highlights | Java checks outcome-specific language and supplies the player, score and sequence |
| Ask the Match | Classifies natural-language questions into approved statistics | Java computes answers from the innings snapshot and refuses unsupported requests |

If provider credentials are absent, the app uses local rules and factual templates. In provider mode, an unavailable moderation service returns 503 and leaves the message unpublished.

See [ARCHITECTURE.md](ARCHITECTURE.md) for a module-by-module walkthrough and the interview questions.

