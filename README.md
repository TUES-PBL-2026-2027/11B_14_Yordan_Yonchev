# GoalGrid — Уеб система за футболни турнири

> **Фаза 2: Code — Backend имплементация (Java 25 + PostgreSQL 18)**  
> **Изготвил:** Йордан Йончев, 11Б клас, №14 (`11B_14_Yordan_Yonchev`)  
> **Документи и артефакти:**  
> - Фаза 1 — Планиране: [docs/Phase1_Plan_11B_14_Yordan_Yonchev.pdf](docs/Phase1_Plan_11B_14_Yordan_Yonchev.pdf)  
> - Фаза 1 — Моделиране (E/R модел и SQL схема): [docs/Phase1_Modeling_11B_14_Yordan_Yonchev.pdf](docs/Phase1_Modeling_11B_14_Yordan_Yonchev.pdf)  
> - Идемпотентен PostgreSQL 18 DDL скрипт: [db/setup.sql](db/setup.sql)  
> - Backend код и тестове: `src/main/java/bg/tues/goalgrid/`, `src/test/java/bg/tues/goalgrid/`, `pom.xml`, `Dockerfile`, `docker-compose.yml`

---

## 1. Общо описание и концепция

**GoalGrid** е уеб приложение за създаване, организиране и проследяване на футболни турнири. Системата работи като **отворена споделена платформа без потребителски акаунти и автентикация** — всички потребители ползват една обща релационна база данни без ограничения, в която могат да създават отбори, да организират турнири със случаен жребий и да въвеждат резултати от изиграни мачове.

Проектът интегрира практическите изисквания от четири учебни предмета:
- **ООП (Java 25):** Чист домейн модел с енкапсулация, композиция пред дълбоки йерархии на наследяване, абстракция и полиморфизъм.
- **Разработка на софтуер:** Трислойна архитектура с еднопосочни зависимости (`UI → Logic → Data`), Repository зад интерфейс, Constructor Injection, три целенасочени GoF шаблона (**Strategy**, **State**, **Observer**), Clean Code и **JUnit 5** unit тестове.
- **Бази данни (`db-curriculum-2026`):** **PostgreSQL 18** в Docker контейнер с 3NF/BCNF нормализация, съставен първичен ключ (`PRIMARY KEY (tournament_id, team_id)`), референтни действия (`ON DELETE CASCADE / RESTRICT / SET NULL`), `CHECK` ограничения, `JOIN`, агрегации, `CTE (WITH)` и SQL `VIEW` с прозоречна функция `RANK() OVER`.
- **ВОТ:** Разгръщане в стандартен **Kubernetes (`k8s` / `kubeadm`)** клъстер върху виртуална машина с **Rocky Linux** (`Ingress`, `Deployment`, `StatefulSet`, `PVC`, `ConfigMap`, `Secret`, `firewalld`).

---

## 2. Функционални изисквания

### 2.1. Управление на футболни отбори (Teams)
- **Създаване и преглед:** Всеки отбор съдържа *уникално име*, *година на създаване*, *емблема* (качване на снимка или URL адрес) и *име на треньор*.
- **Редактиране и изтриване:** Отборите могат да се редактират свободно; изтриване е позволено само ако отборът не участва в турнир (гарантирано и чрез SQL `ON DELETE RESTRICT`).

### 2.2. Управление на турнири и случаен жребий (Tournaments)
Поддържат се два формата на турнири — **Директни елиминации (`KNOCKOUT`)** и **Лига / Всеки срещу всеки (`LEAGUE`)**:
1. **Създаване в чернова (`DRAFT`) и избор на отбори:** Потребителят въвежда име, начална дата, избира формат и маркира кои от съществуващите отбори в базата ще участват (от **2 до 16 отбора** при елиминации; минимум 3 отбора при лига).
   - **Предупреждение при нечетен брой (или не-степен на 2) отбори в елиминации:** Докато потребителят подбира отбори, бизнес логиката (`KnockoutStrategy.evaluateTeamSelection`) връща предупреждение (`selectionEvaluation.warnings` с код `ODD_TEAM_COUNT_BYE` или `NON_POWER_OF_TWO_BYE`), че ако броят остане така, един или повече отбори ще бъдат поставени директно в следващия кръг (служебно класиране / bye — напр. при 3 отбора победителят от Отбор 1 срещу Отбор 2 играе директно срещу Отбор 3).
2. **Потвърждаване (`Confirm`) и автоматичен случаен жребий:**
   - Списъкът с участници се заключва, турнирът преминава в състояние `IN_PROGRESS`, а всички избрани отбори получават статус `ACTIVE` (продължаващи).
   - Системата разбърква избраните отбори на случаен принцип (`Collections.shuffle`).
   - **При Директни елиминации:** Генерира се цялото дърво на турнира (напр. при 8 отбора: 4 Четвъртфинала → 2 Полуфинала → 1 Финал). При непълен брой (напр. 3, 5, 6, 7 отбора) излишните места до следващата степен на 2 се запълват със служебно класиране (bye), като отборите се поставят директно в слот (`HOME`/`AWAY`) на втория кръг (мачовете с 1 чакащ отбор остават `PENDING_TEAMS` с `hasByeSlot=true`, а с 2 bye отбора стават директно `SCHEDULED`).
   - **При Лига (Всеки срещу всеки):** Чрез кръговия алгоритъм на Бергер се генерират всички кръгове и мачове със случайно разпределени домакинства и дати.

### 2.3. Мачове, резултати и проследяване на прогреса (Matches)
- **Данни за мач:** Дата и час, турнир, фаза/кръг, домакин, гост, статус (`PENDING_TEAMS`, `SCHEDULED`, `FINISHED`), голове в редовното време (`home_score`, `away_score`), голове от дузпи при равенство в елиминации (`penalty_home_score`, `penalty_away_score`) и победител (`winner_team_id`).
- **Приключване на мач в Елиминации:**
  - Загубилият отбор автоматично получава статус `ELIMINATED` (отпаднал).
  - Победителят запазва статус `ACTIVE` (продължаващ) и **автоматично се записва** в съответния слот (`HOME` или `AWAY`) на следващия мач (`next_match_id`). Когато и двата слота на следващия мач се запълнят, той става `SCHEDULED`.
  - При завършване на Финала победителят става `CHAMPION`, а турнирът преминава в `COMPLETED`.
- **Приключване на мач в Лига:** Допуска се равенство. Таблицата с класиране не дублира изчислими стойности в базата, а се изчислява динамично чрез PostgreSQL изглед `VIEW league_standings` (3 т. за победа, 1 т. за равенство, 0 т. за загуба, голова разлика и ранг чрез `RANK() OVER`). След последния мач водачът става `CHAMPION`, а турнирът — `COMPLETED`.

---

## 3. Технологичен стек

| Слой / Предмет | Избрани технологии | Обосновка и роля |
| :--- | :--- | :--- |
| **Frontend** (Уеб UI) | **HTML5, CSS3, Bootstrap 5, Vanilla JavaScript (Fetch API)** | Максимално популярен и тривиален стек. UI слоят **не съдържа бизнес правила и SQL** — само визуализира данни и извиква REST API чрез `fetch()`. |
| **Backend** (ООП, РС) | **Чиста Java 25** (JDK `HttpServer`, `JDBC`, `Jackson`, Maven, **JUnit 5**) | Директна обектно-ориентирана реализация с ясни слоеве, зависимости през интерфейси (Constructor Injection), параметризирани `PreparedStatement` заявки и изолирани unit тестове. |
| **База данни** (БД) | **PostgreSQL 18** + **чист SQL (`setup.sql` / `psql`)** | Стриктно по `db-curriculum-2026`: 3NF/BCNF, съставен PK, `ON DELETE CASCADE/RESTRICT/SET NULL`, `CHECK`, `JOIN`, агрегации, `CTE` и `VIEW` с `RANK() OVER`. |
| **Контейнери и оркестрация** (БД, ВОТ) | **Kubernetes (`k8s` / `kubeadm`), Docker & Docker Compose, Nginx** | Стандартен Kubernetes (Namespace `goalgrid`): `Ingress`, `Deployment` (×2 реплики за `frontend`/`backend` с health probes), `StatefulSet` + `PVC` за PostgreSQL 18; `docker compose` за локална разработка. |
| **Виртуализация** (ВОТ) | **Rocky Linux VM** (VirtualBox / KVM-QEMU), **containerd**, **firewalld**, **SSH** | RHEL-съвместима сървърна ВМ (ресурсите се определят според средата при разгръщане), хостваща Kubernetes (`kubeadm`, `kubelet`, `kubectl`) и защитна стена `firewalld`. |

---

## 4. Системна архитектура, слоеве и Kubernetes (`k8s`)

Кодът е разделен на **три строго изолирани слоя с еднопосочни зависимости** (`presentation → service / domain → repository interfaces ← data`) и се разгръща в стандартен **Kubernetes (`k8s`)** клъстер върху **Rocky Linux VM** (Namespace `goalgrid`):
1. **Входна точка и Презентационен слой (`Ingress` + `frontend` Deployment ×2):** Kubernetes **Ingress Controller** на порт `80` рутира `/` към `frontend-svc` (Nginx Pod-ове с HTML5/Bootstrap 5/JS) и `/api/*` директно към `backend-svc`. UI слоят не съдържа бизнес правила и SQL.
2. **Бизнес слой (`backend` Deployment ×2, Java 25):** Две stateless реплики за Load Balancing и Self-Healing, с Liveness/Readiness проби към `GET /api/health`. Сервизите зависят **само от Repository интерфейсите** и не импортират `java.sql.*`.
3. **Слой за данни (`postgres` StatefulSet ×1 + `PVC`):** PostgreSQL 18 е достъпен единствено вътрешно през `ClusterIP` Service (`postgres-svc:5432`), с `ConfigMap` за `db/setup.sql`, `Secret` за креденшъли, `pg_isready` проби и `PersistentVolumeClaim` (`postgres-pvc`).

**Пакетна структура (`src/main/java/bg/tues/goalgrid/`):**
```text
bg.tues.goalgrid
├── AppMain.java                 # Composition Root (Constructor Injection wiring)
├── web/                         # Presentation: HTTP Handlers & JSON DTOs (no logic, no SQL)
├── service/                     # Business Logic: TeamService, TournamentService, MatchService
│   └── observer/                # MatchResultObserver, BracketProgressionObserver, TournamentCompletionObserver
├── domain/                      # Core Domain (zero JDBC dependencies)
│   ├── model/                   # Team, Tournament, TournamentParticipant, Match, enums
│   ├── state/                   # TournamentState, DraftState, InProgressState, CompletedState
│   ├── strategy/                # TournamentFormatStrategy, KnockoutStrategy, RoundRobinLeagueStrategy
│   └── repository/              # TeamRepository, TournamentRepository, MatchRepository (interfaces)
└── data/
    ├── postgres/                # PostgresTeamRepository, PostgresTournamentRepository, PostgresMatchRepository
    └── memory/                  # InMemory*Repository (for fast isolated unit tests)
```

```mermaid
flowchart TB
  Browser["Клиентски браузър (HTML5 + Bootstrap 5 + Vanilla JS — без бизнес правила и SQL)"]

  subgraph Host["Хост машина (VirtualBox / KVM-QEMU)"]
    subgraph VM["Виртуална машина: Rocky Linux (firewalld: 22/SSH, 80/HTTP) + containerd + kubeadm"]
      subgraph K8s["Kubernetes Cluster (k8s) — Namespace: goalgrid"]
        Ingress["Ingress Controller (:80) - / -> frontend-svc | /api/* -> backend-svc"]
        FrontSvc["Service: frontend-svc (ClusterIP :80) - Deployment: frontend (Nginx ×2)"]
        subgraph BackDep["Service: backend-svc (:8080) - Deployment: backend (Java 25 ×2, /api/health)"]
          Web["web (Handlers & DTOs)"] --> Logic["service + domain (Patterns & Repo Interfaces)"]
          Data["data.postgres (JDBC)"] -.->|"implements"| Logic
        end
        PgSvc["Service: postgres-svc (ClusterIP :5432)"]
        PgSet[("StatefulSet: postgres (PostgreSQL 18 ×1) - pg_isready + ConfigMap + Secret")]
        PVC[("PersistentVolumeClaim: postgres-pvc (/var/lib/postgresql)")]
      end
    end
  end

  Browser -->|"HTTP :80"| Ingress
  Ingress -->|"/"| FrontSvc
  Ingress -->|"/api/*"| Web
  Data -->|"JDBC :5432"| PgSvc
  PgSvc --> PgSet
  PgSet -.->|"mount"| PVC
```

---

## 5. Функционален модел — UML Use Case диаграма

```mermaid
flowchart LR
  User(("Потребител (Без акаунт)"))

  subgraph System["Уеб система за футболни турнири GoalGrid"]
    UC1(["Управление на отбори (създаване, преглед, редакция)"])
    UC1_Sub(["Качване на емблема и данни за треньор"])

    UC2(["Създаване на турнир (Елиминации или Лига)"])
    UC3(["Подбор на участващи отбори от съществуващите"])
    UC4(["Потвърждаване на турнир (Confirm)"])
    UC4_Sub(["Случаен жребий и генериране на мачове"])

    UC5(["Въвеждане на резултат и приключване на мач"])
    UC5_Sub1(["Автоматично класиране напред / отпадане"])
    UC5_Sub2(["Актуално класиране чрез SQL VIEW"])

    UC6(["Преглед на елиминационна схема и класиране"])
  end

  User --> UC1
  User --> UC2
  User --> UC3
  User --> UC4
  User --> UC5
  User --> UC6

  UC1 -.->|"«include»"| UC1_Sub
  UC4 -.->|"«include»"| UC4_Sub
  UC5 -.->|"«include»"| UC5_Sub1
  UC5 -.->|"«include»"| UC5_Sub2
```

---

## 6. Принципи на дизайна и Шаблони за дизайн

### 6.1. Принципи на дизайна и Clean Code
- **Single Responsibility Principle (SRP):** Всеки клас има една ясна отговорност (описва се с едно изречение без „и“). Няма монолитен „Manager“ клас — логиката е разделена в `TeamService`, `TournamentService`, `MatchService`, отделните стратегии и наблюдатели.
- **Зависимост от интерфейси и Constructor Injection:** Всички зависимости се подават през конструктора и се свързват в `AppMain` (без скрито `new Postgres...()` вътре в сервизите).
- **Композиция пред наследяване:** Домейн класовете (`Team`, `Tournament`, `Match`) не изграждат изкуствени йерархии на наследяване; поведението на `Tournament` се композира чрез `TournamentState` и `TournamentFormatStrategy`.
- **Clean Code:** Именувани константи без магически числа (`POINTS_FOR_WIN = 3`, `MIN_LEAGUE_TEAMS = 3`, `MIN_FOUNDED_YEAR = 1850`), кратки методи, fail-fast валидация и домейн изключения без празни `catch` блокове.

### 6.2. Приложени шаблони за дизайн (Проблем → Шаблон → Защо пасва → Къде е в кода)

Включени са само шаблони, които решават реални проблеми в домейна (без Singleton или излишни класове „за бройка“):

| Шаблон | Реален проблем | Защо пасва (Intent) | Къде е в кода |
| :--- | :--- | :--- | :--- |
| **Strategy** | Директните елиминации (4/8/16 отбора, дърво с `nextMatchId`, без равенства) и Лигата (алгоритъм на Бергер, равенства) имат коренно различни правила за жребий и валидация. | Изолира всеки алгоритъм зад общ интерфейс; премахва `if (format == ...)` в `TournamentService` и позволява добавяне на нов формат без промяна на съществуващия код (OCP). | `domain.strategy`: `TournamentFormatStrategy`, `KnockoutStrategy`, `RoundRobinLeagueStrategy` |
| **State** | Операциите над турнир зависят от фазата му: отбори се избират само в `DRAFT`, `confirm()` се извиква веднъж, а резултати се въвеждат само в `IN_PROGRESS`. | Извежда позволените операции и преходи в отделни класове на състоянията, вместо повтарящи се проверки `if (status != ...)` във всеки метод. | `domain.state`: `TournamentState`, `DraftState`, `InProgressState`, `CompletedState` |
| **Observer** | Приключването на мач поражда независими странични ефекти: отпадане на загубилия, записване на победителя в `nextMatch` и проверка за шампион. | Разделя записа на резултата от последствията — `MatchService` уведомява регистрираните наблюдатели с `Match`, без да се превръща в God клас. | `service.observer`: `MatchResultObserver`, `BracketProgressionObserver`, `TournamentCompletionObserver` |
| **Repository** *(Архитектурен)* | Бизнес логиката не трябва да зависи от PostgreSQL/JDBC, за да може хранилището да се подменя и да се тества изолирано. | Поставя интерфейси между логиката и данните: `Postgres*Repository` в продукция и `InMemory*Repository` за unit тестове. | `domain.repository` (интерфейси); `data.postgres` и `data.memory` (имплементации) |

### 6.3. UML Клас диаграма — Домейн модел (композиция, без JDBC течове)

```mermaid
classDiagram
  direction LR

  class Team {
    -Integer teamId
    -String name
    -int foundedYear
    -String emblemUrl
    -String coachName
    -OffsetDateTime createdAt
  }

  class Tournament {
    -Integer tournamentId
    -String name
    -TournamentFormat format
    -TournamentState state
    -LocalDate startDate
    -Integer winnerTeamId
    +addParticipant(Team team) void
    +confirm(TournamentFormatStrategy s) List~Match~
    +complete(int championTeamId) void
  }

  class TournamentParticipant {
    -int tournamentId
    -int teamId
    -ParticipationStatus status
    +activate() void
    +eliminate() void
    +crownChampion() void
  }

  class Match {
    -Integer matchId
    -int tournamentId
    -MatchStage stage
    -int roundNumber
    -int bracketPosition
    -Integer homeTeamId
    -Integer awayTeamId
    -OffsetDateTime matchDate
    -MatchStatus status
    -Integer homeScore
    -Integer awayScore
    -Integer penaltyHomeScore
    -Integer penaltyAwayScore
    -Integer winnerTeamId
    -Integer nextMatchId
    -MatchSlot nextMatchSlot
    +recordResult(int h, int a, Integer ph, Integer pa, boolean drawAllowed) void
    +assignTeamToSlot(int teamId, MatchSlot slot) void
  }

  Tournament "1" *-- "0..*" TournamentParticipant : participants
  TournamentParticipant "0..*" --> "1" Team : team
  Tournament "1" *-- "0..*" Match : matches
  Match "0..*" --> "0..1" Team : home / away / winner
  Match "0..2" --> "0..1" Match : nextMatchId
```

### 6.4. UML Клас диаграма — Strategy, State, Observer и Repository интерфейси

```mermaid
classDiagram
  direction TB

  class TournamentFormatStrategy {
    «interface»
    +validateTeams(int count) void
    +generateMatches(Tournament t, List~Team~ teams) List~Match~
  }
  class KnockoutStrategy
  class RoundRobinLeagueStrategy

  class TournamentState {
    «interface»
    +addParticipant(Tournament t, Team team) void
    +confirm(Tournament t, TournamentFormatStrategy s) List~Match~
    +ensureCanRecordMatch() void
  }
  class DraftState
  class InProgressState
  class CompletedState

  class MatchResultObserver {
    «interface»
    +onMatchCompleted(Match completedMatch) void
  }
  class BracketProgressionObserver
  class TournamentCompletionObserver

  class MatchRepository {
    «interface»
    +save(Match m) Match
    +findById(int id) Optional~Match~
    +findByTournament(int tid) List~Match~
  }
  class PostgresMatchRepository
  class InMemoryMatchRepository

  TournamentFormatStrategy <|.. KnockoutStrategy
  TournamentFormatStrategy <|.. RoundRobinLeagueStrategy
  TournamentState <|.. DraftState
  TournamentState <|.. InProgressState
  TournamentState <|.. CompletedState
  MatchResultObserver <|.. BracketProgressionObserver
  MatchResultObserver <|.. TournamentCompletionObserver
  MatchRepository <|.. PostgresMatchRepository
  MatchRepository <|.. InMemoryMatchRepository
```

---

## 7. Релационна база данни — PostgreSQL 18 модел (`db-curriculum-2026`)

Дизайнът на базата данни използва само концепции от учебната програма по Бази данни на PostgreSQL:
- **Уроци 01–04:** Тип `text` за свободен текст с `CHECK` ограничения; M:N свързваща таблица `tournament_teams` със **съставен първичен ключ** `PRIMARY KEY (tournament_id, team_id)` и референтни действия (`ON DELETE CASCADE`, `ON DELETE RESTRICT`, `ON DELETE SET NULL`).
- **Нормализация в 3NF / BCNF:** Таблицата `tournament_teams` не съхранява денормализирани броячи за победи, голове и точки (избягват се update аномалии).
- **Уроци 06–09 (`JOIN`, агрегации, `CTE`, `VIEW` и Window функции):**
  - Елиминационното дърво се обхожда чрез рефлексивен `LEFT JOIN` върху `matches.next_match_id`.
  - Класирането в Лига се извлича чрез изглед `VIEW league_standings`, изграден с `CTE (WITH)`, `LEFT JOIN` (запазва отборите с 0 изиграни мача), `GROUP BY` / `COUNT` / `SUM` и прозоречна функция `RANK() OVER (PARTITION BY tournament_id ORDER BY points DESC, goal_diff DESC, goals_for DESC)`.

```mermaid
erDiagram
  TEAMS {
    INTEGER team_id PK
    TEXT name UK
    INTEGER founded_year
    TEXT emblem_url
    TEXT coach_name
    TIMESTAMPTZ created_at
  }

  TOURNAMENTS {
    INTEGER tournament_id PK
    TEXT name
    TEXT format
    TEXT status
    DATE start_date
    INTEGER winner_team_id FK
    TIMESTAMPTZ created_at
  }

  TOURNAMENT_TEAMS {
    INTEGER tournament_id PK,FK
    INTEGER team_id PK,FK
    TEXT participation_status
  }

  MATCHES {
    INTEGER match_id PK
    INTEGER tournament_id FK
    TEXT stage
    INTEGER round_number
    INTEGER bracket_position
    INTEGER home_team_id FK
    INTEGER away_team_id FK
    TIMESTAMPTZ match_date
    TEXT status
    INTEGER home_score
    INTEGER away_score
    INTEGER penalty_home_score
    INTEGER penalty_away_score
    INTEGER winner_team_id FK
    INTEGER next_match_id FK
    TEXT next_match_slot
  }

  TEAMS ||--o{ TOURNAMENT_TEAMS : "ON_DELETE_RESTRICT"
  TOURNAMENTS ||--|{ TOURNAMENT_TEAMS : "ON_DELETE_CASCADE"
  TOURNAMENTS ||--o{ MATCHES : "ON_DELETE_CASCADE"
  TEAMS ||--o{ MATCHES : "home_away_winner"
  TEAMS ||--o{ TOURNAMENTS : "champion"
  MATCHES ||--o{ MATCHES : "next_match_id"
```

---

## 8. Динамичен модел — UML Sequence и State диаграми

### 8.1. Sequence диаграма — Потвърждаване със случаен жребий и приключване на мач

```mermaid
sequenceDiagram
  autonumber
  actor U as Потребител (Браузър)
  participant H as HTTP Handler (web)
  participant TS as TournamentService
  participant MS as MatchService
  participant St as KnockoutStrategy
  participant Obs as BracketProgressionObserver
  participant Repo as Repository Interfaces

  Note over U,Repo: Сценарий А: Потвърждаване на турнир и случаен жребий (Confirm)
  U->>H: POST /api/tournaments/{id}/confirm
  H->>TS: confirmTournament(id)
  TS->>Repo: findTournament(id) + findParticipants(id)
  TS->>St: generateMatches(tournament, teams)
  St->>St: Collections.shuffle(teams) - случаен жребий
  St-->>TS: Свързано дърво от мачове (QF -> SF -> Final)
  TS->>Repo: saveMatches(matches) + updateStatus(IN_PROGRESS)
  TS-->>H: TournamentDetailDTO (JSON)
  H-->>U: 200 OK (Визуализация на схемата)

  Note over U,Repo: Сценарий Б: Приключване на мач и автоматично класиране напред
  U->>H: PATCH /api/matches/{matchId}/result
  H->>MS: recordResult(matchId, dto)
  MS->>Repo: findMatch(matchId) + findTournament(tournamentId)
  MS->>MS: state.ensureCanRecordMatch() + match.recordResult()
  MS->>Repo: updateMatch(match)
  MS->>Obs: onMatchCompleted(match)
  Obs->>Repo: updateParticipantStatus(loserId, ELIMINATED)
  Obs->>Repo: assignWinnerToNextMatch(nextMatchId, slot, winnerId)
  MS-->>H: MatchResponseDTO (JSON)
  H-->>U: 200 OK (Обновена схема / VIEW класиране)
```

### 8.2. State диаграми — Състояния на Турнир и на Отбор в турнира

```mermaid
stateDiagram-v2
  direction LR
  [*] --> DRAFT : Създаване + избор на отбори
  DRAFT --> IN_PROGRESS : confirm() [Случаен жребий]
  IN_PROGRESS --> IN_PROGRESS : Запис на резултат от мач
  IN_PROGRESS --> COMPLETED : Завършен Финал / последен кръг
  COMPLETED --> [*]
```

```mermaid
stateDiagram-v2
  direction LR
  [*] --> REGISTERED : Избран в DRAFT
  REGISTERED --> ACTIVE : Потвърден турнир
  ACTIVE --> ACTIVE : Победа (продължава)
  ACTIVE --> ELIMINATED : Загуба в елиминации
  ACTIVE --> CHAMPION : Победител в турнира
  ELIMINATED --> [*]
  CHAMPION --> [*]
```

---

## 9. Основни REST API крайни точки

| HTTP Метод | Крайна точка (Endpoint) | Описание |
| :--- | :--- | :--- |
| `GET / POST` | `/api/teams` | Списък с всички отбори / Създаване на нов отбор (име, година, емблема, треньор). |
| `GET / PUT / DELETE` | `/api/teams/{id}` | Преглед / Редакция / Изтриване на отбор (защитено чрез `ON DELETE RESTRICT`). |
| `POST` | `/api/teams/{id}/emblem` | Качване на изображение за емблема (PNG/JPEG/WEBP/SVG до 2 MB). |
| `GET` | `/api/uploads/{filename}` | Връщане на качена емблема. |
| `GET / POST` | `/api/tournaments` | Списък с турнири / Създаване на нов турнир в чернова (`DRAFT`). |
| `GET` | `/api/tournaments/validate-selection?format=...&teamCount=...` | Проверка на живо за предупреждения (напр. нечетен брой отбори при елиминации) още преди потвърждаване. |
| `GET / DELETE` | `/api/tournaments/{id}` | Детайли за турнир (включително `selectionEvaluation`) / Изтриване на турнир. |
| `POST / PUT` | `/api/tournaments/{id}/teams` | Добавяне / Замяна на участващи отбори в `tournament_teams` (позволено само в `DRAFT`). |
| `DELETE` | `/api/tournaments/{id}/teams/{teamId}` | Премахване на отбор от турнир в `DRAFT`. |
| `GET` | `/api/tournaments/{id}/selection-warning` | Връща предупреждения за текущия избор (или подаден `?teamCount=N`). |
| `POST` | `/api/tournaments/{id}/confirm` | Потвърждаване на турнира и генериране на мачовете на случаен принцип (включително директно поставяне / bye при нечетен брой или не-степен на 2). |
| `GET` | `/api/tournaments/{id}/bracket` | Извличане на елиминационната схема или класирането от `VIEW league_standings`. |
| `GET` | `/api/matches/{id}` | Детайли за конкретен мач. |
| `PATCH` | `/api/matches/{id}/result` | Въвеждане на резултат от приключен мач и уведомяване на наблюдателите. |
| `GET` | `/api/health` | Health-check за Kubernetes Liveness и Readiness проби. |

---

## 10. Стратегия за тестване, Архитектурни решения и Стартиране

### 10.1. Unit тестване (JUnit 5 + In-Memory Repositories)
Бизнес логиката се тества изолирано чрез **JUnit 5** върху `InMemory*Repository` (без нужда от работещ PostgreSQL или Docker), покривайки нормални сценарии, гранични случаи и невалидни входове (**39 unit теста**):
- `KnockoutStrategyTest`: валидация на диапазона `2..16`, липса на warning при степени на 2 (`2, 4, 8, 16`), warning `ODD_TEAM_COUNT_BYE` при нечетен брой (с конкретен пример при 3 отбора), warning `NON_POWER_OF_TWO_BYE` при четен не-степен на 2 (`6, 10, 12, 14`), коректна bye схема за всяко N ∈ [2..16] (`N - 1` мача, всеки отбор точно веднъж).
- `TournamentServiceTest`: динамично включване/изключване на warning при промяна на избраните отбори (`2 → 3 → 4 → 3`) и State Pattern защита след `confirm()`.
- `MatchServiceAndObserverTest`: равенство без дузпи в елиминации (`IllegalArgumentException`), завършване на 3-отборен и 5-отборен елиминационен турнир с bye до шампион, 8-отборен турнир, 3-отборна лига с равенство и класиране.
- `RoundRobinLeagueStrategyTest`: алгоритъм на Бергер за четен и нечетен брой отбори.
- `TeamServiceTest`: CRUD, дублирани имена, невалидни полета и защита при изтриване на отбор, участващ в турнир.

### 10.2. Ключови архитектурни решения (Избрано vs Отхвърлено)
| Решение | Избрано | Отхвърлено |
| :--- | :--- | :--- |
| **Достъп до данните** | **Repository интерфейси + JDBC слой** — бизнес логиката не съдържа SQL; в продукция се подава `Postgres*Repository`, а при тестове — `InMemory*Repository`. | **Директен SQL в сервизите или UI** — смесва слоевете, обвързва логиката с конкретна БД и прави изолираните unit тестове невъзможни без работещ PostgreSQL. |
| **Класиране в Лига** | **SQL `VIEW league_standings`** (`CTE` + `LEFT JOIN` + `GROUP BY` + `RANK() OVER`) — стриктна 3NF без update аномалии. | **Колони `points / wins / goals` в `tournament_teams`** — дублиране на изчислими данни (нарушава 3NF). |
| **Разширяемост („What if?“)** | **Strategy + State + Observer + Repository** — нов формат на турнир или ново хранилище се добавят с нов клас без промяна на сервизите. | **Един `TournamentManager` с `if/else`** — нарушава SRP/OCP и затруднява поддръжката. |

### 10.3. Команди за стартиране и тестване (Фаза 2)

```bash
# Локална разработка (Docker Compose: PostgreSQL 18 + Java 25 Backend)
cp .env.example .env
docker compose up -d --build

# Стартиране на всички JUnit 5 unit тестове и пакетиране на shaded JAR
mvn -B test package

# (Ако нямате локален Maven/JDK 25 — през официалния Docker образ)
docker run --rm -v "$(pwd):/workspace" -w /workspace maven:3.9-eclipse-temurin-25 mvn -B test package

# Проверка на health endpoint
curl http://localhost:8080/api/health
```
