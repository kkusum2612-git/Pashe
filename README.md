# Pashe

**A digital healthcare companion for emergency assistance and everyday care.**

Pashe is a full-stack healthcare platform designed to connect patients, caregivers, blood donors, ambulance operators, and pharmacies through a unified application. It aims to make healthcare services more accessible, coordinated, and responsive in Bangladesh.

## Features

### Guardian SOS
- Emergency SOS alerts and location sharing
- Trusted contact and Care Circle management
- Scheduled safety check-ins
- Emergency incident management

### Ambulance Services
- Verified ambulance directory
- Upfront fare estimation
- Ambulance booking and dispatch
- Live tracking and secure location sharing
- Trip history, ratings, and downloadable receipts

### Blood Network
- Donor registration and profile management
- Emergency blood requests
- Donor matching and notifications
- Donation confirmation and history

### Health Passport
- Centralized personal health information
- Medical history and emergency health records
- Convenient access to essential medical information

### Medicine Care
- Medication schedules and reminders
- Medicine intake and adherence tracking
- Missed-dose alerts and caregiver monitoring
- Medicine requests and pharmacy coordination

## Technology Stack

| Layer | Technologies |
| --- | --- |
| Frontend | React, TypeScript, Vite, CSS |
| Backend | Java 21, Spring Boot, Spring MVC |
| Database | PostgreSQL |
| Security | Spring Security, JWT |
| Database Migration | Flyway |
| Build Tools | Maven, npm |
| Containerization | Docker, Docker Compose |
| Testing | JUnit, Mockito, Vitest |
| Version Control | Git, GitHub |

## Architecture

Pashe follows the Model-View-Controller (MVC) architecture with a feature-based modular structure.

- **Model** — Manages application data and persistence.
- **View** — Provides a responsive and consistent React user interface.
- **Controller** — Handles REST API requests and responses.
- **Service** — Encapsulates business logic.
- **Repository** — Manages database operations.

Each feature is organized independently while sharing common authentication, security, and interface components.

## Project Structure

```text
Pashe/
├── backend/          # Spring Boot REST API
├── frontend/         # React application
├── docs/             # Project documentation
├── compose.yaml      # Docker configuration
├── .env.example      # Environment variable template
└── README.md
```

## Getting Started

### Prerequisites

- Java JDK 21
- Node.js 22 and npm
- Docker Desktop
- Git

### 1. Clone the Repository

```bash
git clone https://github.com/kkusum2612-git/Pashe.git
cd Pashe
```

### 2. Configure Environment Variables

Create a `.env` file using the provided template.

```powershell
Copy-Item .env.example .env
```

Configure the database credentials, authentication secrets, API keys, and other required environment variables.

### 3. Start the Database

```bash
docker compose up -d postgres
```

Flyway automatically applies database migrations when the backend starts.

### 4. Start the Backend

```powershell
cd backend
$env:SPRING_PROFILES_ACTIVE = "dev"
$env:SPRING_CONFIG_IMPORT = "file:../.env[.properties]"
.\mvnw.cmd spring-boot:run
```

### 5. Start the Frontend

Open another terminal from the project root.

```bash
cd frontend
npm ci
npm run dev
```

### Local Access

| Service | Address |
| --- | --- |
| Frontend | http://localhost:5173 |
| Backend | http://localhost:8080 |
| Health Check | http://localhost:8080/api/v1/health |
| PostgreSQL | localhost:5433 |

## Testing

### Backend

```powershell
cd backend
.\mvnw.cmd test
```

### Frontend

```bash
cd frontend
npm test -- --run
npm run lint
npm run build
```

## Development Workflow

The project follows a feature-branch development workflow.

| Branch | Purpose |
| --- | --- |
| `main` | Stable releases |
| `develop` | Integrated development |
| `feature/*` | Individual feature development |
| `fix/*` | Bug fixes |

All changes are developed on separate branches and integrated through pull requests into `develop`. Tested releases are subsequently merged into `main`.

## Security and Privacy

- Role-based access control
- JWT-based authentication
- Secure password storage
- Environment-based credential management
- Access restrictions for sensitive healthcare information

## Academic Information

This project was developed as part of **CSE470 — Software Engineering** at **BRAC University**.

**Team 07**

Pashe demonstrates the practical application of software engineering principles, including requirements analysis, modular architecture, collaborative development, Agile methodology, and automated testing.

---

> **Pashe (পাশে)** — By your side, when it matters most.
