# LocalChat Architecture and Technology Guide

## 1. Purpose

LocalChat is a local-development messaging system for one-to-one conversations.
It is designed to run entirely on one workstation while still behaving like a
small production-style realtime application.

The intended runtime consists of:

- one Spring Boot backend process;
- one MySQL server on the same machine;
- one Vite development server for the React application; and
- multiple independent browser sessions, such as Chrome, Firefox, and Brave.

Each browser maintains its own local authentication session. This makes it
possible to sign in as Alice in Chrome, Bob in Firefox, and Carol in Brave and
then exchange messages through the same backend.

The application intentionally does not include cloud infrastructure, external
identity providers, distributed brokers, push notifications, or group chat.
Those are possible future extensions, but they are outside the current scope.

## 2. Architectural goals

The design emphasizes the following qualities.

### 2.1 Local operation

Every required service can run on the developer's machine. The frontend does
not require hosted assets, and the backend does not call third-party APIs.

### 2.2 Realtime delivery

An open conversation receives newly sent messages without polling. WebSocket
provides the persistent connection and STOMP provides destinations, frames,
subscriptions, and user-addressed delivery on top of that connection.

### 2.3 Durable history

MySQL stores users and messages. Restarting Spring Boot does not delete either
accounts or conversations. Hibernate recreates Java objects from the persisted
rows when history is requested.

### 2.4 Clear boundaries

HTTP controllers handle transport concerns, services implement application
rules, repositories handle persistence, and DTOs define the public contract.
The React client follows a similar separation between API calls, session UI,
chat UI, pure utilities, and shared types.

### 2.5 Testability

Business rules live outside controllers and React rendering where possible.
Backend services can be tested with mocked repositories. Frontend merge,
selection, and formatting logic is implemented as pure functions.

### 2.6 Appropriate simplicity

The application uses Spring's in-process simple message broker because there is
one backend instance. It uses schema auto-update for convenient local startup.
Both choices should be revisited before a multi-instance or production launch.

## 3. System context

```mermaid
flowchart LR
    Chrome[Chrome\nAlice] -->|HTTP + WebSocket| Backend
    Firefox[Firefox\nBob] -->|HTTP + WebSocket| Backend
    Brave[Brave\nCarol] -->|HTTP + WebSocket| Backend

    Frontend[Vite React server\nlocalhost:5173] -. serves .-> Chrome
    Frontend -. serves .-> Firefox
    Frontend -. serves .-> Brave

    Backend[Spring Boot\nlocalhost:8080] -->|JDBC| MySQL[(MySQL\nsimple_messaging)]
```

The browser is the only direct consumer of the backend. All durable state goes
through Spring Boot; browsers never connect directly to MySQL.

## 4. Runtime topology

| Process | Default address | Responsibility |
| --- | --- | --- |
| MySQL | `localhost:3306` | Durable accounts and chat messages |
| Spring Boot | `localhost:8080` | REST API, authentication, STOMP endpoint, business rules |
| Vite | `localhost:5173` | Development-time frontend assets and hot reload |
| Browser tabs | user selected | Independent UI and local JWT storage |

The Vite server is only needed during development. `npm run build` produces a
static `dist` directory that could be served by any static file server, though
this repository intentionally does not configure deployment.

## 5. Repository map

```text
simple-messaging-app/
├── ARCHITECTURE.md              # This document
├── README.md                    # Setup and daily-use instructions
├── mysql/
│   └── init.sql                 # Creates the local database
├── backend/
│   ├── pom.xml                  # Maven dependencies and Java version
│   └── src/
│       ├── main/
│       │   ├── java/com/example/messaging/
│       │   │   ├── config/      # HTTP security, CORS, STOMP broker
│       │   │   ├── controller/  # REST and WebSocket entry points
│       │   │   ├── domain/      # JPA entities
│       │   │   ├── dto/         # Public request/response contracts
│       │   │   ├── exception/   # Error translation
│       │   │   ├── repository/  # Spring Data persistence ports
│       │   │   ├── security/    # JWT filters and STOMP authentication
│       │   │   └── service/     # Application use cases
│       │   └── resources/
│       │       └── application.yml
│       └── test/                # Integration and focused unit tests
└── frontend/
    ├── package.json             # Scripts and JavaScript dependencies
    ├── vite.config.ts           # Vite and Vitest configuration
    └── src/
        ├── App.tsx              # Session bootstrap and authentication UI
        ├── api.ts               # Typed REST transport
        ├── chatUtils.ts         # Pure conversation helpers
        ├── components/Chat.tsx  # Directory, history, STOMP, and composer
        ├── types.ts             # API model interfaces
        ├── styles.css           # Responsive presentation
        └── test/setup.ts        # Shared DOM-test setup
```

## 6. Technology stack

### 6.1 Backend technologies

| Technology | Role | Reason for selection |
| --- | --- | --- |
| Java 21 | Language target | Long-term-support baseline with records and modern language features |
| Spring Boot 3.4 | Application platform | Dependency management, auto-configuration, embedded Tomcat |
| Spring MVC | REST transport | Annotation-based JSON endpoints and validation integration |
| Spring WebSocket | Realtime transport | Native WebSocket endpoint and STOMP message handling |
| Spring Security | Security boundary | Stateless request authentication and password encoders |
| Spring Data JPA | Persistence abstraction | Repository interfaces and transaction integration |
| Hibernate | JPA implementation | Entity mapping and MySQL schema updates |
| MySQL Connector/J | Database driver | JDBC communication with the local MySQL server |
| JJWT | Token implementation | HMAC signing, parsing, subject, and expiration validation |
| Jakarta Validation | Input validation | Declarative constraints on REST and STOMP payloads |
| Maven | Build system | Compilation, dependency resolution, tests, and packaging |
| JUnit 5 | Test framework | Backend test discovery and lifecycle |
| Mockito | Unit-test isolation | Repository and infrastructure test doubles |
| AssertJ | Assertions | Readable fluent assertions for Java tests |
| H2 | Test database | Fast isolated integration tests in MySQL compatibility mode |

### 6.2 Frontend technologies

| Technology | Role | Reason for selection |
| --- | --- | --- |
| React 19 | UI model | Component state, effects, and declarative rendering |
| TypeScript | Type system | Compile-time validation of API and message contracts |
| Vite | Development/build tool | Fast local server and optimized static production build |
| `@stomp/stompjs` | STOMP client | Subscriptions, publishing, heartbeats, and reconnect support |
| Fetch API | REST client | Native browser HTTP transport without an extra client library |
| CSS | Presentation | Custom responsive interface without a UI framework dependency |
| Vitest | Frontend test runner | Vite-compatible transforms and fast unit tests |
| Testing Library | Component testing | User-oriented DOM queries and interactions |
| jsdom | Browser simulation | DOM, local storage, and form behavior in Node tests |

## 7. Backend component model

```mermaid
flowchart TD
    HTTP[HTTP request] --> SecurityFilter[JWT authentication filter]
    SecurityFilter --> RestController[REST controller]
    RestController --> Service[Application service]
    Service --> Repository[Spring Data repository]
    Repository --> Hibernate[Hibernate / JPA]
    Hibernate --> MySQL[(MySQL)]

    WS[STOMP frame] --> ChannelInterceptor[STOMP auth interceptor]
    ChannelInterceptor --> WSController[WebSocket controller]
    WSController --> Service
    WSController --> Broker[Simple message broker]
    Broker --> UserQueue[/user/queue/messages]
```

### 7.1 Configuration layer

`SecurityConfig` defines the stateless HTTP security chain.

- CSRF is disabled because authentication is not cookie based.
- sessions are stateless;
- registration and login are public;
- the WebSocket handshake endpoint is public at the HTTP layer;
- all other REST endpoints require authentication;
- CORS permits the configured local frontend origins; and
- `JwtAuthenticationFilter` runs before username/password filters.

`WebSocketConfig` defines the STOMP protocol layout.

- `/ws` is the WebSocket handshake endpoint;
- `/app` identifies messages handled by application controllers;
- `/queue` is handled by the in-memory broker; and
- `/user` enables principal-specific destinations.

The HTTP handshake cannot reliably carry the JavaScript client's custom bearer
header in all browsers. Authentication therefore happens on the STOMP
`CONNECT` frame inside `WebSocketAuthChannelInterceptor`.

### 7.2 Controller layer

Controllers translate external operations into service calls.

| Controller | Transport | Operations |
| --- | --- | --- |
| `AuthController` | REST | register, login, current profile |
| `UserController` | REST | list other users |
| `MessageController` | REST | read recent conversation history |
| `ChatWebSocketController` | STOMP | persist and fan out a new message |

Controllers deliberately avoid direct repository access. This keeps
transaction boundaries and business rules in the service layer.

### 7.3 Service layer

`AuthService` owns registration and login.

- usernames are trimmed and converted to lowercase;
- duplicate usernames are rejected;
- display names are trimmed;
- passwords are BCrypt encoded before persistence;
- login delegates credential checking to Spring Security; and
- successful registration or login returns a signed JWT.

`UserService` exposes public user views. Password hashes never appear in a
`UserResponse`.

`MessageService` owns message and history rules.

- a sender cannot message themselves;
- whitespace-only messages are rejected;
- content is trimmed before persistence;
- both sender and recipient must exist;
- history requests are limited to between 1 and 200 records; and
- repository results are reversed from newest-first query order into the
  chronological order expected by the UI.

### 7.4 Repository layer

`UserRepository` provides username lookup, uniqueness checks, and the contact
list query that excludes the authenticated user.

`ChatMessageRepository` uses one JPQL query for both directions of a
conversation. It fetches sender and recipient in the same query to avoid lazy
loading after the transaction closes. Results are newest first so the database
can efficiently apply the page limit.

### 7.5 DTO layer

DTOs prevent persistence objects from becoming accidental API contracts.

- `RegisterRequest` carries new-account fields and validation constraints.
- `LoginRequest` carries credentials.
- `AuthResponse` combines the JWT with the public user profile.
- `UserResponse` exposes only safe account fields.
- `ChatMessageRequest` carries a recipient and content.
- `ChatMessageResponse` contains stable IDs, both public participant names,
  content, and the server timestamp.

Java records make these payloads immutable data carriers.

## 8. Frontend component model

```mermaid
flowchart TD
    Main[main.tsx] --> App[App.tsx]
    App -->|no valid session| Auth[Authentication form]
    App -->|valid session| Chat[Chat.tsx]
    Auth --> API[api.ts]
    Chat --> API
    Chat --> STOMP[STOMP Client]
    Chat --> Utils[chatUtils.ts]
    API --> Backend[Spring Boot]
    STOMP --> Backend
```

### 8.1 Session bootstrap

`App` reads `localchat-session` from browser local storage. A stored token is
not trusted blindly: the app calls `GET /api/auth/me` before showing the chat.

If validation succeeds, the returned profile refreshes the stored profile. If
it fails, the stale session is removed and the login screen is displayed.

Because local storage belongs to a browser profile, three different browsers
can remain signed in as three different users simultaneously.

### 8.2 REST client

`api.ts` centralizes the backend base URL, JSON encoding, authorization header,
response parsing, and error normalization.

Transport failures become a message that tells the developer to check the
Spring Boot process. Structured backend errors preserve their specific message.
Unstructured failures fall back to the HTTP status code.

### 8.3 Chat state

`Chat` owns the following client-side state:

| State | Meaning |
| --- | --- |
| `users` | Other registered accounts available for chat |
| `selectedUser` | Contact whose conversation is open |
| `messages` | Chronological messages for the open conversation |
| `unread` | Per-username counters for closed conversations |
| `draft` | Current composer content |
| `connected` | Whether STOMP is connected |
| loading flags | Directory and history request progress |
| `error` | Latest actionable transport error |

The selected user is mirrored in a ref. STOMP callbacks outlive the render that
created them, so the ref lets callbacks inspect the current selection without
rebuilding the entire WebSocket connection whenever a contact changes.

### 8.4 Pure chat utilities

`chatUtils.ts` contains deterministic operations that do not depend on React.

- `avatarText` derives compact initials.
- `formatTime` formats the server timestamp in the browser locale.
- `getOtherParticipantUsername` identifies the contact for an event.
- `messageBelongsToConversation` protects against selection races.
- `incrementUnread` updates counters immutably.
- `mergeMessages` combines REST history and WebSocket events.

Message IDs are the deduplication key. This matters because the same message can
arrive through the live subscription while a history request is also in flight.

## 9. Data model

```mermaid
erDiagram
    APP_USERS ||--o{ CHAT_MESSAGES : sends
    APP_USERS ||--o{ CHAT_MESSAGES : receives

    APP_USERS {
        bigint id PK
        varchar username UK
        varchar display_name
        varchar password_hash
        timestamp created_at
    }

    CHAT_MESSAGES {
        bigint id PK
        bigint sender_id FK
        bigint recipient_id FK
        varchar content
        timestamp sent_at
    }
```

### 9.1 Users

`app_users.username` is unique and is the security principal name. The current
implementation treats usernames as lowercase application identifiers.

The password column contains a BCrypt hash, never the original password. BCrypt
also embeds its salt and work factor in the stored representation.

### 9.2 Messages

Every message references exactly one sender and one recipient. This directly
models the current one-to-one scope. Content is limited to 2,000 characters.

Two composite indexes support either direction of the conversation query:

- `(sender_id, recipient_id, sent_at)`; and
- `(recipient_id, sender_id, sent_at)`.

The server creates `sent_at`; browser clocks are not trusted for ordering.

## 10. Public REST contract

### 10.1 Register

```http
POST /api/auth/register
Content-Type: application/json

{
  "username": "alice",
  "displayName": "Alice",
  "password": "password123"
}
```

Returns HTTP `201` with a token and public profile.

### 10.2 Login

```http
POST /api/auth/login
Content-Type: application/json

{
  "username": "alice",
  "password": "password123"
}
```

Returns HTTP `200` with the same response shape as registration.

### 10.3 Current profile

```http
GET /api/auth/me
Authorization: Bearer <jwt>
```

Used both for profile retrieval and stored-session validation.

### 10.4 User directory

```http
GET /api/users
Authorization: Bearer <jwt>
```

Returns all other accounts ordered by display name.

### 10.5 Conversation history

```http
GET /api/messages/bob?limit=200
Authorization: Bearer <jwt>
```

Returns up to 200 recent messages in chronological order.

## 11. STOMP contract

### 11.1 Connection

The client opens a native WebSocket to `/ws` and sends:

```text
CONNECT
Authorization:Bearer <jwt>
```

The interceptor verifies the signature, expiration, and subject, then attaches
the username as the WebSocket session principal.

### 11.2 Subscription

Each authenticated browser subscribes to:

```text
/user/queue/messages
```

Spring resolves this logical user destination to session-specific broker
destinations. A client does not need to know another session's identifier.

### 11.3 Sending

The client publishes to:

```text
/app/chat.send
```

with a JSON body:

```json
{
  "recipientUsername": "bob",
  "content": "Hello Bob"
}
```

The principal supplies the sender identity. The request body is not permitted
to claim a sender, preventing straightforward sender impersonation.

## 12. Authentication flows

### 12.1 Registration sequence

```mermaid
sequenceDiagram
    participant B as Browser
    participant A as AuthController
    participant S as AuthService
    participant D as MySQL
    participant J as JwtService

    B->>A: POST /api/auth/register
    A->>S: validated RegisterRequest
    S->>D: check username
    S->>S: BCrypt encode password
    S->>D: insert app_user
    S->>J: sign username
    J-->>S: JWT
    S-->>B: 201 AuthResponse
    B->>B: save session in localStorage
```

### 12.2 REST authentication sequence

```mermaid
sequenceDiagram
    participant B as Browser
    participant F as JwtAuthenticationFilter
    participant J as JwtService
    participant C as Controller

    B->>F: request + Authorization header
    F->>J: parse and validate token
    J-->>F: username
    F->>F: create SecurityContext principal
    F->>C: authenticated request
    C-->>B: JSON response
```

### 12.3 WebSocket authentication sequence

```mermaid
sequenceDiagram
    participant B as Browser STOMP client
    participant W as /ws endpoint
    participant I as Channel interceptor
    participant J as JwtService
    participant M as Message controller

    B->>W: WebSocket upgrade
    B->>I: STOMP CONNECT + bearer token
    I->>J: validate token
    J-->>I: username
    I->>I: attach Principal
    I-->>B: CONNECTED
    B->>M: SEND /app/chat.send
    M->>M: principal.getName() identifies sender
```

## 13. Message delivery flow

```mermaid
sequenceDiagram
    participant A as Alice browser
    participant C as ChatWebSocketController
    participant S as MessageService
    participant D as MySQL
    participant M as STOMP broker
    participant B as Bob browser

    A->>C: SEND /app/chat.send
    C->>S: send(alice, request)
    S->>D: lookup Alice and Bob
    S->>D: insert chat_message
    D-->>S: persisted message + ID + timestamp
    S-->>C: ChatMessageResponse
    C->>M: sendToUser(alice)
    C->>M: sendToUser(bob)
    M-->>A: /user/queue/messages
    M-->>B: /user/queue/messages
```

The server publishes the persisted response rather than the untrusted request.
Both participants receive the canonical database ID and server timestamp.

The sender also receives the message from the server. The UI therefore does not
need an optimistic temporary message or temporary ID.

## 14. History and live-event reconciliation

History loading and WebSocket delivery can overlap:

1. the user selects Bob;
2. the browser starts `GET /api/messages/bob`;
3. Bob sends a message before the history response arrives;
4. the WebSocket subscription appends that new message;
5. the history response arrives and may contain the same database message; and
6. `mergeMessages` deduplicates by ID and sorts the combined result.

This is a small but important consistency rule. Replacing the message list with
the REST response would sometimes make a just-arrived message disappear.

## 15. Transactions and consistency

Registration and message sending use write transactions. History and user
queries use read-only transactions.

A message is sent to the broker only after `MessageService.send` returns a
persisted entity. If persistence fails, no successful message response is
published by the controller.

The current simple broker is in memory. An offline recipient does not receive a
queued push when reconnecting, but the message is safe in MySQL and appears the
next time that recipient opens the conversation history.

There are no delivery receipts or read receipts in the current schema.

## 16. Security model

### 16.1 Implemented controls

- passwords are BCrypt hashed;
- JWTs are HMAC signed and expire after the configured duration;
- protected REST routes require a valid bearer token;
- STOMP connections require a valid bearer token;
- sender identity comes from the authenticated principal;
- request payloads have validation constraints;
- message content has a database and validation length limit;
- entities are mapped to safe response DTOs;
- CORS is limited to configured local origins; and
- server-side lookups ensure both conversation participants exist.

### 16.2 Local-development assumptions

The default configuration uses HTTP and `ws`, not TLS. This is reasonable for
loopback-only development but not for an untrusted network.

The repository contains a deterministic development JWT secret so the app works
immediately. A shared or deployed environment must provide a random secret via
`JWT_SECRET` and keep it outside version control.

`ddl-auto: update` is convenient locally. Production systems should use
reviewed, versioned migrations such as Flyway or Liquibase.

### 16.3 Not yet implemented

- token refresh and explicit server-side token revocation;
- account lockout or login rate limiting;
- password reset;
- end-to-end message encryption;
- message-level authorization beyond the one-to-one participant rules;
- audit logging;
- attachment malware scanning; and
- TLS termination.

## 17. Error handling

`GlobalExceptionHandler` converts backend exceptions into a consistent payload:

```json
{
  "status": 400,
  "message": "Username is already taken",
  "timestamp": "2026-01-10T12:34:56Z"
}
```

Validation failures combine field messages into a readable response. Invalid
credentials return `401`, missing resources return `404`, and invalid domain
operations return `400`.

The frontend attempts to parse this structure. If it cannot, it reports the
HTTP status. Network failures use a separate message because there is no HTTP
response to inspect.

STOMP connection failures are displayed in the chat status area. The client
retries after three seconds and sends heartbeats every ten seconds.

## 18. Configuration reference

### 18.1 Backend environment variables

| Variable | Default | Meaning |
| --- | --- | --- |
| `DB_URL` | local `simple_messaging` JDBC URL | MySQL connection and options |
| `DB_USERNAME` | `root` | MySQL user |
| `DB_PASSWORD` | empty | MySQL password |
| `SERVER_PORT` | `8080` | Backend HTTP/WebSocket port |
| `JWT_SECRET` | development value | HMAC signing material |
| `JWT_EXPIRATION_MS` | `86400000` | Token validity, default 24 hours |
| `CORS_ALLOWED_ORIGINS` | two local Vite origins | Comma-separated browser origins |

### 18.2 Frontend environment variables

| Variable | Default | Meaning |
| --- | --- | --- |
| `VITE_API_URL` | `http://localhost:8080` | REST base and derived WebSocket host |

Vite exposes only variables prefixed with `VITE_` to browser code.

## 19. Testing strategy

### 19.1 Backend integration tests

`MessagingApplicationTests` starts the Spring context with an H2 database in
MySQL compatibility mode. It verifies that registration hashes passwords,
login returns a token, messages persist in chronological history, and the STOMP
interceptor attaches a principal.

### 19.2 Backend unit tests

Focused suites isolate individual rules:

- `AuthServiceTests` covers normalization, hashing, duplicates, and login;
- `MessageServiceTests` covers trimming, participants, history order, and limits;
- `UserServiceTests` covers public mapping and directory behavior;
- `JwtServiceTests` covers subjects, ownership, expiry, tampering, and key size;
- `WebSocketAuthChannelInterceptorTests` covers valid and invalid STOMP frames.

Mockito keeps these tests independent from Spring and the database.

### 19.3 Frontend transport tests

`api.test.ts` replaces `fetch` and verifies URLs, methods, JSON bodies, bearer
headers, encoded path values, structured errors, unstructured errors, and
network failures.

### 19.4 Frontend component tests

`App.test.tsx` renders the authentication UI in jsdom and interacts with it as a
user would. It covers login, registration, errors, restored sessions, expired
sessions, storage updates, and logout.

### 19.5 Frontend utility tests

`chatUtils.test.ts` covers initials, timestamps, participant selection,
conversation filtering, immutable unread counters, chronological ordering, and
WebSocket/REST deduplication.

### 19.6 Commands

```bash
cd backend
mvn test

cd ../frontend
npm test
npm run build
```

The backend tests do not need the developer's MySQL server. They use the H2
configuration under `src/test/resources`.

## 20. Local operating procedure

1. Start the local MySQL service.
2. Run `mysql -u root -p < mysql/init.sql` once.
3. Export database credentials when they differ from the defaults.
4. Start Spring Boot from `backend` with `mvn spring-boot:run`.
5. Start Vite from `frontend` with `npm run dev`.
6. Open `http://localhost:5173` in each browser.
7. Register a distinct account in every browser.
8. Refresh the people list if another account was registered afterward.
9. Select a contact and send a message.

If REST calls fail, verify port 8080 and MySQL connectivity. If the UI loads but
realtime status remains disconnected, inspect the backend log for STOMP token
or allowed-origin errors.

## 21. Scaling boundaries

The present design assumes one backend JVM.

The in-memory STOMP broker knows only sessions connected to that JVM. Running a
second backend instance would split subscriptions and could prevent recipients
from receiving each other's live messages.

To scale horizontally, introduce a shared broker or broker relay, shared token
configuration, a load balancer with WebSocket support, and proper database
migrations. The persistence model can remain MySQL initially, but conversation
pagination and database index monitoring become more important as history
grows.

The current history API returns only the latest page and has no cursor. A larger
system should use cursor-based pagination based on `(sent_at, id)`.

## 22. Extension paths

### 22.1 Delivery and read receipts

Add delivery/read timestamps or a per-user message-state table. Publish receipt
events over a separate STOMP application destination and update bubble status
by message ID.

### 22.2 Presence

Track WebSocket connect/disconnect events and publish short-lived presence
changes. Presence is ephemeral and should not be confused with durable account
state.

### 22.3 Typing indicators

Typing indicators should be transient broker events, not database rows. Apply
client throttling and a timeout so a missing stop event does not leave a user
permanently marked as typing.

### 22.4 Group chat

Introduce `conversations` and `conversation_members` tables. Messages would
reference a conversation rather than a single recipient. Authorization must
verify membership on both history reads and sends.

### 22.5 Attachments

Store attachment metadata in MySQL and bytes outside the message row. For a
strictly local app, a configured filesystem directory is sufficient. Validate
size and type, generate non-user-controlled filenames, and protect downloads.

### 22.6 Message editing and deletion

Add `edited_at` and a deletion model. Publish update events keyed by message ID
so each open browser can replace or remove an existing bubble.

### 22.7 Database migrations

Adopt Flyway before the first schema evolution that must preserve important
data. Replace `ddl-auto: update` with `validate` after migrations own the schema.

## 23. Architecture decisions

### ADR-001: React with Vite instead of server-rendered Next.js

The application is an authenticated client-side messenger with no SEO or public
server-rendering requirement. Vite gives a smaller local runtime and simpler
separation from the Java backend.

### ADR-002: Native WebSocket with STOMP

Raw WebSocket would require a custom message envelope, subscription semantics,
and routing rules. STOMP supplies these concepts and integrates directly with
Spring's user destinations.

### ADR-003: JWT for both HTTP and STOMP

A single token format keeps browser session handling consistent across both
transports. The REST filter reads an HTTP header; the channel interceptor reads
the STOMP `CONNECT` header.

### ADR-004: MySQL as the default database

The stated requirement is persistence across backend restarts, and MySQL is
already installed on the target workstation. H2 remains test-only so automated
tests are isolated from developer data.

### ADR-005: Server-authoritative message identity

The browser publishes only recipient and content. The backend supplies sender,
database ID, and timestamp. This reduces impersonation risk and makes REST and
WebSocket representations consistent.

### ADR-006: In-process broker for the local single-node scope

An external broker would add operational cost without improving the required
one-process scenario. The limitation is documented so it is not mistaken for a
horizontal-scaling design.

## 24. Glossary

| Term | Meaning in this project |
| --- | --- |
| Principal | Authenticated username attached to HTTP or STOMP processing |
| JWT | Signed token containing username, issue time, and expiration |
| STOMP | Text messaging protocol layered on the WebSocket connection |
| Application destination | `/app/...` route handled by a Spring controller |
| User destination | `/user/...` route resolved for an authenticated principal |
| Broker | Component that routes subscribed STOMP messages |
| DTO | Transport-specific data object separate from a JPA entity |
| Entity | Java object mapped to a database table |
| Repository | Persistence interface implemented by Spring Data |
| Transaction | Atomic database work boundary managed by Spring |
| CORS | Browser policy controlling cross-origin frontend requests |
| Heartbeat | Periodic STOMP traffic used to notice broken connections |
| H2 | In-memory relational database used only by automated backend tests |
| Reconciliation | Merging history and live events without duplicates |

## 25. Summary

LocalChat uses two complementary transports: REST for account operations,
directory lookup, and history; STOMP over WebSocket for new-message delivery.
Both transports share the same JWT identity. Spring services enforce the rules,
JPA persists the durable state in MySQL, and React reconciles persisted history
with live events using stable database IDs.

The result is deliberately small enough to run on one laptop while preserving
the boundaries, security concepts, and tests needed to evolve it safely.
