# ╔══════════════════════════════════════════════════════════════╗
# ║               💬  CONCURRENT CHAT SYSTEM                    ║
# ║        Industrial-Grade Multi-Client Chat Server            ║
# ╚══════════════════════════════════════════════════════════════╝

A concurrent, multi-client chat system built with **Java 17+** demonstrating production-level systems architecture, design patterns, and concurrency primitives.

```
          ┌──────────┐      ┌───────────────┐      ┌──────────┐
 Client ──▶  Session  ──▶  MessageBroker   ──▶  Broadcast  │
          │  Manager  │      │  (Observer)   │      │  to All  │
          └──────────┘      └──────┬────────┘      └──────────┘
                                   │
                           ┌───────▼───────┐
                           │  /msg <user>  │  ← private DM
                           └───────────────┘
```

---

## ✨ Architecture

| Component | Pattern / Technology | Purpose |
|---|---|---|
| `SessionManager` | ConcurrentHashMap, Observer Subject | Thread-safe user registry with O(1) lookups |
| `MessageBroadcaster` | Observer Pattern, CopyOnWriteArrayList | Decoupled message delivery with backpressure handling |
| `CommandDispatcher` | Command Pattern, LinkedHashMap | Extensible slash command routing |
| `ClientHandler` | Runnable, MessageObserver | Per-client state encapsulation and lifecycle |
| `HeartbeatMonitor` | ScheduledExecutorService | Ghost connection detection and pruning |
| `ChatServer` | ThreadPoolExecutor, Shutdown Hook | Resource-pooled connection handling with graceful shutdown |
| `ChatMessage` | Record (Java 17+) | Immutable wire-format DTO |

---

## 🧬 Design Patterns

- **Observer Pattern**: `MessageBroadcaster` → `MessageObserver` (implemented by `ClientHandler`)
- **Command Pattern**: `Command` sealed interface → `ListCommand`, `MsgCommand`, `QuitCommand`, `HelpCommand`
- **SOLID Principles**: Single Responsibility (per-class concerns), Open/Closed (extensible commands), Interface Segregation (focused interfaces)

---

## 🚀 Build & Run

### Compile

```bash
javac -d out src/com/chat/protocol/*.java src/com/chat/server/logging/*.java src/com/chat/server/*.java src/com/chat/server/command/*.java src/com/chat/client/*.java
```

### Start Server

```bash
java -cp out com.chat.server.ChatServer [port]
# Default port: 9000
```

### Start Client

```bash
java -cp out com.chat.client.ChatClient [host] [port]
# Default: localhost 9000
```

---

## 💻 Commands

| Command | Description |
|---|---|
| `/help` | Show all available commands |
| `/list` | List all online users |
| `/msg <user> <text>` | Send a private message |
| `/quit` | Disconnect from the server |
| *(any text)* | Broadcast to all users |

---

## 🔑 Key Features

| Feature | Implementation |
|---------|---------------|
| **Thread Pool** | Bounded `ThreadPoolExecutor` with `CallerRunsPolicy` backpressure |
| **Heartbeat** | 30s ping interval, 60s timeout for ghost pruning |
| **Graceful Shutdown** | JVM shutdown hook notifies all clients before exit |
| **Backpressure Detection** | `PrintWriter.checkError()` detects full socket buffers |
| **Structured Logging** | `[timestamp] [LEVEL] [Class] message` format |
| **Exception Handling** | Differentiates `SocketException`, `EOFException`, `SocketTimeoutException` |
| **Try-with-resources** | Auto-closing sockets in `ClientHandler` |
| **Java 17+ Features** | Records, Text Blocks, Sealed Interfaces, Pattern Matching Switch |

---

## ⚙️ Tech Stack

| Component | Technology |
|-----------|-----------|
| **Language** | Java 17+ |
| **Concurrency** | ThreadPoolExecutor, ConcurrentHashMap, CopyOnWriteArrayList |
| **Networking** | Java NIO Sockets |
| **Architecture** | Observer + Command Patterns, SOLID |

---

## 📜 License

MIT

---

<div align="center">
<sub>Engineered for concurrency. Built for scale.</sub>
</div>
