# Local Messaging App

A local, one-to-one messaging application with persistent users and chat history.

For the component model, data flows, security boundaries, technology choices, and extension guidance, see [ARCHITECTURE.md](ARCHITECTURE.md).

- **Backend:** Java 21, Spring Boot, Spring Security, JPA, MySQL, WebSocket/STOMP
- **Frontend:** React, TypeScript, Vite
- **Realtime:** authenticated STOMP messages over a native WebSocket connection
- **Persistence:** MySQL for accounts and messages across restarts

## Prerequisites

- Java 21 or newer
- Maven 3.9+
- Node.js 20+ and npm
- MySQL 8+

## 1. Create the database

Start MySQL, then run:

```bash
mysql -u root -p < mysql/init.sql
```

The script creates a database named `simple_messaging`. Spring Boot creates and updates the tables when it starts.

If your MySQL login is not `root`, or it has a password, export the matching values before starting the backend:

```bash
export DB_USERNAME=root
export DB_PASSWORD='your-mysql-password'
```

You can also override `DB_URL`. Its default is:

```text
jdbc:mysql://localhost:3306/simple_messaging?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC
```

## 2. Start the backend

```bash
cd backend
mvn spring-boot:run
```

The API and WebSocket endpoint run at `http://localhost:8080`.

For local development, the JWT signing secret has a safe-length default. To use your own:

```bash
export JWT_SECRET='replace-this-with-at-least-32-random-characters'
```

## 3. Start the frontend

In a second terminal:

```bash
cd frontend
npm install
npm run dev
```

Open `http://localhost:5173` in Chrome, Firefox, and Brave. Register a different account in each browser, select another user, and start chatting. Each browser has its own local storage, so the sessions remain independent.

If the backend runs somewhere else, set `VITE_API_URL` before starting Vite, for example:

```bash
VITE_API_URL=http://localhost:8080 npm run dev
```

## Verification

```bash
cd backend && mvn test
cd ../frontend && npm test && npm run build
```

## Local API overview

| Method / destination | Purpose |
| --- | --- |
| `POST /api/auth/register` | Create an account and sign in |
| `POST /api/auth/login` | Sign in |
| `GET /api/auth/me` | Get the signed-in user |
| `GET /api/users` | List available chat users |
| `GET /api/messages/{username}` | Load recent one-to-one history |
| WebSocket `/ws` | STOMP connection endpoint |
| STOMP send `/app/chat.send` | Send a message |
| STOMP subscribe `/user/queue/messages` | Receive messages sent by either participant |

Passwords are BCrypt-hashed. The local JWT is used for both REST requests and the STOMP `CONNECT` frame. This project intentionally targets local development and has no cloud deployment configuration.
