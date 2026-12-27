# Krikbuzz Live architecture

```mermaid
flowchart LR
    Browser[React and Bootstrap] -->|REST and bearer token| API[REST controllers]
    Browser <-->|Native WebSocket| Socket[LiveSocket]
    API --> Security[Spring Security and JWT]
    API --> Services[Application services]
    Schedule[Simulator] --> Services
    Services --> Data[Spring Data JPA]
    Data --> DB[(PostgreSQL)]
    DB -->|Ordered replay| Socket
    Services -->|After commit| AI[AI and commentary worker]
    AI --> Provider[LLM API]
    AI --> Data
    Services -->|Committed wicket| Push[Web Push worker]
    Push -->|Encrypted notification| Worker[Browser service worker]
    Services --> Relay[(Redis pub/sub)]
    AI --> Relay
    Relay --> Socket
```

## Walk through the modules

1. **Authentication.** Start at `Api.signup` and `AuthService`. The request validates the email, password, and name. `Registration` inserts an account, and the database rejects duplicate emails. BCrypt hashes the password. The server issues an eight-hour JWT with the account's email and role. Spring Security verifies its signature, issuer, and expiration and checks the admin route. Sign-up always assigns `fan`. React keeps the session in tab-scoped sessionStorage across refreshes and clears it on logout, expiry or an authenticated 401. The frontend reads the expiry for its timer. Spring remains responsible for authorization.
2. **Simulator and scoring.** `Simulator` calls `MatchService.simulate`. The service locks the `demo` match row before `CricketRules` applies a delivery. Every delivery takes the next sequence number. A wide or no-ball contributes one extra and leaves the legal-delivery count unchanged. Six legal deliveries close an over. A five-over limit or ten wickets closes the innings. The batting sides alternate, and the sequence continues across innings and server restarts. The simulator models scoring, wickets and strike changes with simplified match rules. Each innings runs to its own limit.
3. **Realtime and replay.** Every committed delivery is an immutable row with the score after that delivery. `LiveSocket` keeps the last sent sequence for each connection. It requests an ordered batch of up to 100 rows after that number, shares a query among clients with the same cursor, and sends the batch through a socket writer pool. The browser advances its own cursor after processing each ball. On disconnect it opens another socket with that cursor, so the next query reads the missing balls and then naturally reaches live play. The REST replay endpoint reads the same log. Redis delivers a wake-up across instances; polling also catches up if a wake-up is lost.
4. **Predictions and leaderboard.** The prediction write and simulator both lock the match row. The writer that acquires the lock first determines whether the prediction precedes the first delivery. The database also enforces one row per fan, innings and over. The end of an over settles predictions in the same transaction that records the delivery. An exact bucket earns 10 points, an adjacent bucket earns 3, and the remaining combination earns 0. An unfinished final over at all-out uses its recorded total. If all-out makes the next predicted over impossible, the service removes those unsettled picks.
5. **Fan chat.** `ChatRateLimit` locks the author's account and records an attempt before moderation starts. A rolling ten-second count caps attempts at five across instances, including blocked messages. Approved messages are persisted and then broadcast. React renders them as text. Recent history is fetched on reconnect to recover missed chat messages.
6. **AI and grounding.** `ChatModeration` normalizes text and sends the full message to Gemini for contextual classification. The server broadcasts only approved messages. A block returns 422. If the configured classifier fails, obvious abuse is blocked and other messages return 503. `BallCommentary` sends each committed delivery to the model on a background thread. Java checks the outcome vocabulary and a single BATTER placeholder, inserts the actual name and appends the official score and sequence. Each record tracks whether the model draft was accepted. `MatchQuestions` lets Gemini select a statistic from an allowlist. The model cannot issue SQL. Java filters delivery rows to a single innings and sequence snapshot, then calculates the result. Unsupported questions receive a refusal. A smaller offline phrase matcher handles provider outages.
7. **Frontend.** `useMatch` owns the browser cursor, WebSocket lifecycle, reconnection backoff and local score cache. `main.jsx` renders the scorecard, chat, predictions, leaderboard and questions. Vite proxies in development and Nginx proxies in Compose, so browser traffic uses the same origin. In a production build the service worker caches the app shell, and local storage provides the last score offline.

8. **Wicket notifications.** The browser subscribes using the public VAPID key. Signed-in fans can register or remove a browser subscription. Only the backend instance that commits a wicket dispatches it. A separate executor encrypts the delivery for each browser and sends it to a supported HTTPS push service. Expired subscriptions are removed on HTTP 404 or 410. Redis replay never triggers a second alert. Notifications are best effort and expire after 60 seconds.

## Data model

| Table | Key | Purpose |
| --- | --- | --- |
| `accounts` | Normalized email | Name, BCrypt hash, and role |
| `match_state` | Match ID | Simulation checkpoint, row lock, current innings and sequence |
| `balls` | Global sequence for this demo | Delivery details and cumulative score snapshot |
| `predictions` | Generated ID; unique fan, innings, over | Bucket and points once settled |
| `chat_attempts` | Generated ID; indexed fan and timestamp | Rolling rate-limit timestamps |
| `chat_messages` | Generated ID | Approved chat history |
| `commentary` | Ball sequence | One commentary line per recorded ball |
| `innings_summaries` | Innings number | Three stored highlights |
| `wicket_subscriptions` | Browser endpoint | Browser public key and authentication secret for opt-in wicket notifications |

The data model focuses on one demo match. Supporting several simultaneous matches would require match IDs on the stream tables, per-match sequence keys, scheduled simulators, and per-match limits for fan activity. Hibernate initializes the demo schema. A maintained deployment would use versioned migrations.

## Interview walkthrough

**A fan last saw ball 72 and comes back during ball 75. What happens?** The browser connects to `/ws?matchId=demo&since=72`. The server reads 73, 74 and 75 in that order and then continues from 75. One writer sends for a given connection at a time. Redis is optional for correctness because the rows are already committed in PostgreSQL. If the browser receives a sequence gap, it reconnects with its last processed sequence.

**What stops AI from inventing the score?** The provider returns a label from a short list. The backend validates it and renders a fixed answer from actual records. The top scorer comes from summing batter runs, so wides and no-balls do not boost a player's total. If the question has no supported match statistic, the server refuses it. Moderation classifier quality depends on the configured model and the local filter.

**What breaks first at 100,000 fans?** The individual socket connections, outgoing bytes, and per-connection sender work dominate fan-out. REST calls triggered by over completions also concentrate load on the database. Spread connections across WebSocket gateway instances, publish a pre-serialized event per match, cache popular read endpoints, and use PostgreSQL for replay. Measure open connections, cursor lag, socket write latency and database query load before adding capacity.

## Reliability and trade-offs

- The match row serializes delivery creation and prediction locking. It gives the small demo a clear state transition, with a contention cost on writes.
- The server estimates a delivery interval of about 2.5 seconds with a shared timestamp and lock. PostgreSQL is the authority for deliveries; Redis pub/sub is an ephemeral relay.
- The score feed survives AI timeouts and Redis outages. Commentary runs in a bounded executor and is persisted after generation. A recovery job scans for committed deliveries or finished innings that still lack output and retries them after a grace period.
- Replay queries deliberately return every ball after the cursor. Over a long-running match, stale REST cursors can produce large responses. WebSockets already page replay reads.
- WebSocket chat and AI events are best effort. Slow or reconnecting clients recover the recent view using REST. Only the ball stream has a required ordered replay contract.
- For the offline bonus, the app stores the last scorecard after a visit. Audio recognition depends on the browser and may use the browser provider's transcription service.

