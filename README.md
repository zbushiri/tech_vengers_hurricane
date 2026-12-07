<h1 align="center">Gamecock Relief Network</h1>

<p align="center">
  A JavaFX disaster-relief app that connects residents who need help with volunteers and open shelters during a hurricane.
</p>

<p align="center">
  <img alt="Java 25" src="https://img.shields.io/badge/Java-25-73000A?logo=openjdk&logoColor=white">
  <img alt="JavaFX 25" src="https://img.shields.io/badge/JavaFX-25-171717">
  <img alt="Maven" src="https://img.shields.io/badge/build-Maven-73000A?logo=apachemaven&logoColor=white">
  <img alt="JUnit" src="https://img.shields.io/badge/tests-700%2B%20JUnit-171717">
</p>

<p align="center">
  <b>Team Tech-vengers</b> · CSCE 247 Software Engineering · University of South Carolina
</p>

<p align="center">
  <img src="docs/screenshots/volunteer-home.png" alt="Volunteer home page showing priority-sorted relief requests" width="900">
</p>

## Overview

When a storm hits, residents need to ask for help and find a safe shelter, and
volunteers need to know which requests matter most. Gamecock Relief Network
does both in one desktop app. Residents submit and track requests. Verified
volunteers see the most urgent requests first, claim one, drive to it, and
mark it complete. Everyone can find open shelters on a map with driving
directions.

🎬 **[Watch the GUI demo on YouTube](https://youtu.be/xaUXw0hhfXo)**

## Features

**For residents**
- Create an account with password rules and an editable profile
- Submit a relief request with household members, pets, and medical needs
- Track each request from submitted to assigned to complete
- Mark yourself safe or unsafe and see the nearest open shelter

**For volunteers**
- Requests sorted by priority: medical and hazard first, then food, shelter,
  and transportation, then supplies, with larger households moved up
- Claim a request, start the trip, and mark it complete
- A trip sheet PDF for every assignment, with contacts and household details
- Go available or unavailable, with a background-check gate before claiming

**For everyone**
- Shelter list with capacity, services, and open or full status
- Interactive map, travel time and distance estimates, and driving directions
- Data saved to JSON files, so nothing is lost between sessions

## Screenshots

| Sign in | Resident home |
|:---:|:---:|
| <img src="docs/screenshots/sign-in.png" alt="Sign in page"> | <img src="docs/screenshots/resident-home.png" alt="Resident home"> |
| **Request help** | **Shelter map** |
| <img src="docs/screenshots/request-form.png" alt="New request form"> | <img src="docs/screenshots/shelter-map.png" alt="Map of nearby shelters"> |
| **Driving route and directions** | **Manage shelter** |
| <img src="docs/screenshots/shelter-route.png" alt="Driving route to a shelter"> | <img src="docs/screenshots/manage-shelter.png" alt="Manage shelter dialog"> |

## Tech Stack

| Area | Tools |
|------|-------|
| Language | Java 25 |
| UI | JavaFX with FXML and CSS (custom garnet and black theme) |
| Build | Maven |
| Maps and routing | OpenRouteService API, Leaflet in a JavaFX WebView |
| PDFs | Apache PDFBox |
| Data | JSON files in `json/` |
| Testing | JUnit 4 (700+ tests) |
| Design | Figma prototype, UML class and sequence diagrams |

## How It Is Built

```text
src/main/java
├── model/         domain classes and the HurricaneReliefApp facade
├── controllers/   JavaFX screen controllers
├── location/      address parsing, geocoding, and routing
└── techvengers_hurricane/   App entry point
src/main/resources/techvengers_hurricane   FXML layouts, CSS, fonts, images
json/              users, shelters, requests, and hurricane data
docs/              requirements, UML diagrams, and prototype PDFs
```

Every screen talks to the app through one facade (`HurricaneReliefApp`),
which loads and saves the JSON data and enforces the rules, such as who may
claim a request. The controllers never touch the files directly.

## Getting Started

**You need:** Java 25, Maven, VS Code with the Java Extension Pack, and a free
[OpenRouteService](https://openrouteservice.org/dev/#/signup) API key for the
map and driving directions.

```bash
git clone https://github.com/zbushiri/tech_vengers_hurricane.git
cd tech_vengers_hurricane
cp .env.example .env
```

Open `.env` and set your key (the older name `HURRICANE_API` also works):

```text
MAP_API_KEY=your_api_key
```

The `.env` file is ignored by Git. The app still runs without a key, but the
map and driving distances will not load.

**Run it.** In VS Code, open **Run and Debug**, choose **App**, and press run.
Or from a terminal:

```bash
mvn compile
mvn javafx:run
```

**Run the tests:**

```bash
mvn test
```

### Demo accounts

| Role | Username | Password |
|------|----------|----------|
| Volunteer (Rosa) | `rosadelgado` | `rosa2026` |
| Resident (John) | `johndoe` | `password123` |

### Troubleshooting

- **Map says the key is missing:** check the file is named `.env` and contains
  `MAP_API_KEY=your_api_key`, and start the app with **App** in VS Code so the
  file is loaded.
- **A screen looks out of date:** stop the app and run it again.
- **Maven cannot find a dependency:** run `mvn compile` while online.

## Project Documents

| | |
|---|---|
| 📄 [Requirements Document](docs/requirements.pdf) | 📊 [Requirements Spreadsheet](https://docs.google.com/spreadsheets/d/1-6v7CzIGUt1K67bx0IGyv2CTm_Y1jSjVxjm9yyDrl70/edit?usp=sharing) |
| 📐 [UML Class Diagram](docs/uml-class-diagram.pdf) | 🔁 [Sequence 1: Resident Submits a Request](docs/sequence1.pdf) |
| 🔁 [Sequence 2: Volunteer Claims a Request](docs/sequence2.pdf) | 🎨 [Figma Prototype](https://www.figma.com/make/oama0u3B6kHsmRqiUJsDN9/TechVengers) |
| 🖥️ [Prototype V2 (PDF)](docs/prototype-v2.pdf) | 🗂️ [Prototype V1 (PDF)](docs/app-preview.pdf) |

🎥 [Earlier terminal-version presentation (Oct 26)](https://youtu.be/24qM7z8QZqo) ·
📌 [Project board](https://github.com/users/zbushiri/projects/2/views/1)

> Prototype screens were built with help from AI tools (Figma Make) and reviewed and edited by the team.

## About the Shelter Data

The shelter list uses real Richland County emergency-shelter locations near
Columbia and USC. Capacities, services, occupancy, and open or full status are
demonstration data for this class project, not live public-safety information.
Always confirm current availability with the
[South Carolina Emergency Management Division](https://www.scemd.org/stay-informed/emergency-shelters/)
or the [American Red Cross open-shelter map](https://www.redcross.org/get-help/disaster-relief-and-recovery-services/find-an-open-shelter.html).
Locations come from the
[Richland County emergency-shelter list](https://www.richlandcountysc.gov/Portals/0/Departments/CountyCouncil/Agendas/Council040417.pdf#page=132).

## Team

| Team Member | Role | GitHub |
|-------------|------|--------|
| Tavien Smith | Documentation & Repo Lead | [@CSE-TavienSmith](https://github.com/CSE-TavienSmith) |
| Zaki Bushiri | Dev Lead | [@zbushiri](https://github.com/zbushiri) |
| Ryan Newhouse | Head Designer | [@ryannewhouse11](https://github.com/ryannewhouse11) |
| Nathaniel Sheffield | Backend & Data Developer | [@nathanielsheffield775-jpg](https://github.com/nathanielsheffield775-jpg) |
| Robert Albetel | QA & Testing Lead | [@algalda](https://github.com/algalda) |

`PB` on the project board means **Product Backlog**.
