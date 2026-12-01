# GoalGrid — Уеб система за футболни турнири

> **Фаза 1: Plan — Планиране на софтуерен проект**  
> **Изготвил:** Йордан Йончев, 11Б клас, №14 (`11B_14_Yordan_Yonchev`)  
> **Готов PDF документ за предаване:** [docs/Phase1_Plan_11B_14_Yordan_Yonchev.pdf](docs/Phase1_Plan_11B_14_Yordan_Yonchev.pdf)

---

## 1. Общо описание и концепция

**GoalGrid** е уеб приложение за създаване, организиране и проследяване на футболни турнири. Системата работи като **отворена споделена платформа без потребителски акаунти и автентикация** — всички потребители ползват една обща релационна база данни без ограничения, в която могат да създават отбори, да организират турнири със случаен жребий и да въвеждат резултати от изиграни мачове.

Проектът интегрира практическите изисквания от четири учебни предмета:
- **ООП (Обектно-ориентирано програмиране):** Чист домейн модел на **Java 20** (без външни тежки фреймуърци като Spring Boot) с енкапсулация, наследяване (`BaseEntity`), абстракция и полиморфизъм.
- **Разработка на софтуер:** Трислойна REST архитектура и собствена реализация на класически шаблони за дизайн (**Strategy**, **State**, **Observer**, **Factory / Builder**, **DAO / Repository**, **DTO**).
- **Бази данни:** Релационна SQL база данни (**PostgreSQL 18**) в Docker контейнер, проектирана изцяло по учебната програма (`db-curriculum-2026`): 3NF/BCNF нормализация, съставен първичен ключ за M:N релация, референтни действия (`ON DELETE CASCADE / RESTRICT / SET NULL`), `CHECK` ограничения, `JOIN`, агрегации, `CTE (WITH)` и SQL `VIEW` с прозоречна функция `RANK() OVER`.
- **ВОТ (Виртуализация и облачни технологии):** Разгръщане на контейнерната среда във виртуална машина с **Rocky Linux** (VirtualBox / KVM-QEMU), мрежова конфигурация (Bridged / Port Forwarding) и защитна стена (`firewalld`).

---

## 2. Функционални изисквания

### 2.1. Управление на футболни отбори (Teams)
- **Създаване и преглед:** Всеки отбор съдържа *уникално име*, *година на създаване*, *емблема* (качване на снимка или URL адрес) и *име на треньор*.
- **Редактиране и изтриване:** Отборите могат да се редактират свободно; изтриване е позволено само ако отборът не участва в турнир (гарантирано от PostgreSQL чрез `ON DELETE RESTRICT`).

### 2.2. Управление на турнири и случаен жребий (Tournaments)
Поддържат се два формата на турнири — **Директни елиминации (`KNOCKOUT`)** и **Лига / Всеки срещу всеки (`LEAGUE`)**:
1. **Създаване в чернова (`DRAFT`) и избор на отбори:** Потребителят въвежда име, начална дата, избира формат и маркира кои от съществуващите отбори в базата ще участват (4, 8 или 16 отбора за директни елиминации; минимум 3 отбора за лига).
2. **Потвърждаване (`Confirm`) и автоматичен случаен жребий:**
   - Списъкът с участници се заключва, турнирът преминава в състояние `IN_PROGRESS`, а всички избрани отбори получават статус `ACTIVE` (продължаващи).
   - Системата разбърква избраните отбори на случаен принцип (`Collections.shuffle`).
   - **При Директни елиминации:** Генерира се цялото дърво на турнира (напр. при 8 отбора: 4 Четвъртфинала → 2 Полуфинала → 1 Финал). Първият кръг се попълва със случайните двойки отбори (`SCHEDULED`), а следващите фази се създават предварително като празни слотове (`PENDING_TEAMS`), свързани чрез `next_match_id` и позиция (`HOME` / `AWAY`).
   - **При Лига (Всеки срещу всеки):** Чрез кръговия алгоритъм на Бергер се генерират всички кръгове и мачове със случайно разпределени домакинства и дати.

### 2.3. Мачове, резултати и проследяване на прогреса (Matches)
- **Данни за мач:** Дата и час, турнир, фаза/кръг, домакин, гост, статус (`PENDING_TEAMS`, `SCHEDULED`, `FINISHED`), голове в редовното време (`home_score`, `away_score`), голове от дузпи при равенство в елиминации (`penalty_home_score`, `penalty_away_score`) и победител (`winner_team_id`).
- **Приключване на мач в Елиминации:**
  - Загубилият отбор автоматично получава статус `ELIMINATED` (отпаднал).
  - Победителят запазва статус `ACTIVE` (продължаващ) и **автоматично се записва** в съответния слот (`HOME` или `AWAY`) на следващия мач (`next_match_id`). Когато и двата слота на следващия мач се запълнят, той става `SCHEDULED`.
  - При завършване на Финала победителят става `CHAMPION`, а турнирът преминава в `COMPLETED`.
- **Приключване на мач в Лига:** Допуска се равенство. Таблицата с класиране не съхранява дублирани изчислими стойности в базата, а се изчислява винаги актуално чрез PostgreSQL изглед `VIEW league_standings` (3 т. за победа, 1 т. за равенство, 0 т. за загуба, голова разлика и ранг чрез `RANK() OVER`). След последния мач първият отбор става `CHAMPION`, а турнирът — `COMPLETED`.

---

## 3. Технологичен стек

| Слой / Предмет | Избрани технологии | Обосновка и роля |
| :--- | :--- | :--- |
| **Frontend** (Уеб UI) | **HTML5, CSS3, Bootstrap 5, Vanilla JavaScript (Fetch API)** | Максимално популярен и тривиален стек без сложни компилатори. Bootstrap 5 предоставя готови таблици, карти, форми и модали, а чистият JS извиква REST API чрез `fetch()`. |
| **Backend** (ООП, РС) | **Чиста Java 20** (вграден `HttpServer`, `JDBC`, `Jackson` за JSON, Maven) | Без Spring Boot и без ORM — 100% прозрачен ООП код, собствена реализация на шаблоните за дизайн и параметризирани SQL заявки чрез `PreparedStatement`. |
| **База данни** (БД) | **PostgreSQL 18** + **чист SQL (`setup.sql` / `psql`)** | Стриктно по учебната програма по БД: 3NF/BCNF нормализация, съставен PK, `ON DELETE CASCADE/RESTRICT/SET NULL`, `CHECK`, `JOIN`, агрегации, `CTE` и `VIEW` с window функции. |
| **Контейнери** (БД, ВОТ) | **Docker Engine, Docker Compose, Nginx (Alpine)** | Три контейнера (`frontend`, `backend`, `db` с `pg_isready` healthcheck) във вътрешна мрежа `goalgrid-net` и именовани Docker Volumes (`goalgrid_pgdata`, `uploads_data`). |
| **Виртуализация** (ВОТ) | **Rocky Linux VM** (VirtualBox / KVM-QEMU), **firewalld**, **SSH** | RHEL-съвместима сървърна виртуална машина (ресурсите се определят според средата при разгръщане), мрежов достъп за портове `80` и `22` и конфигуриран `firewalld`. |

---

## 4. Системна архитектура и Виртуализация (ВОТ + Docker)

Приложението използва **трислойна (3-Tier) клиент-сървър архитектура**, разгърната във виртуална машина с **Rocky Linux**:
1. **Презентационен слой (`frontend` — Nginx контейнер):** Обслужва статичните HTML5 / Bootstrap 5 / JS страници на порт `80` и работи като *Reverse Proxy* за `/api/*` и `/uploads/*` към Java 20 контейнера (`:8080`).
2. **Бизнес слой (`backend` — Java 20 контейнер):** Приема заявки чрез вградения `com.sun.net.httpserver.HttpServer`, изпълнява бизнес логиката и шаблоните за дизайн, управлява SQL транзакции през JDBC и съхранява емблемите на отборите във volume `uploads_data`.
3. **Слой за данни (`db` — PostgreSQL 18 контейнер):** Стартира се с `pg_isready` healthcheck, зарежда схемата от `setup.sql` и съхранява данните си в именован том `goalgrid_pgdata` (`/var/lib/postgresql`), така че данните се запазват при рестарт на контейнерите.

```mermaid
flowchart TB
  Browser["Клиентски уеб браузър (Потребител без акаунт)"]

  subgraph Host["Хост машина (VirtualBox / KVM-QEMU)"]
    subgraph VM["Виртуална машина: Rocky Linux (firewalld: 22/SSH, 80/HTTP)"]
      subgraph Docker["Docker Compose — Вътрешна мрежа goalgrid-net"]
        Nginx["frontend: Nginx (:80) - HTML5 + Bootstrap 5 + JS"]
        Backend["backend: Java 20 (:8080) - JDK HttpServer + Design Patterns + JDBC"]
        Postgres[("db: PostgreSQL 18 (:5432) - setup.sql + pg_isready")]
      end
      VolUploads[("Named Volume: uploads_data (Емблеми)")]
      VolDB[("Named Volume: goalgrid_pgdata (/var/lib/postgresql)")]
    end
  end

  Browser -->|"HTTP :80 (UI + Fetch /api/*)"| Nginx
  Nginx -->|"Reverse Proxy :8080"| Backend
  Backend -->|"JDBC (PreparedStatement) :5432"| Postgres
  Backend -.->|"Четене / Запис"| VolUploads
  Postgres -.->|"Персистиране"| VolDB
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

## 6. ООП дизайн и Шаблони за дизайн (Чиста Java 20)

### 6.1. ООП принципи
- **Енкапсулация:** Полетата на домейн обектите са `private` и се модифицират само чрез бизнес методи, които пазят валидността на обекта (напр. `Match.recordResult()`, `TournamentParticipant.eliminate()`).
- **Наследяване:** Абстрактният базов клас `BaseEntity` дефинира общите полета `id` и `createdAt`.
- **Абстракция и Полиморфизъм:** Сервизният слой работи с абстракции (`TournamentFormatStrategy`, `TournamentState`, `MatchResultObserver`), което позволява единна обработка на различни турнирни формати без разклонени `if/else` блокове.

### 6.2. Приложени шаблони за дизайн
| Шаблон (Pattern) | Класове в проекта | Роля в приложението |
| :--- | :--- | :--- |
| **Strategy** *(Поведенчески)* | `TournamentFormatStrategy`, `KnockoutBracketStrategy`, `RoundRobinLeagueStrategy` | Капсулира алгоритъма за случаен жребий и прогресия според формата на турнира (Open/Closed принцип). |
| **State** *(Поведенчески)* | `TournamentState`, `DraftState`, `InProgressState`, `CompletedState` | Ограничава позволените операции според състоянието на турнира (избор на отбори само в `DRAFT`, еднократно `confirm()`, резултати само в `IN_PROGRESS`). |
| **Observer** *(Поведенчески)* | `MatchResultObserver`, `BracketProgressionListener`, `TournamentCompletionListener` | Класически GoF Observer в чиста Java 20: при приключване на мач автоматично премества победителя в `nextMatch`, маркира загубилия като `ELIMINATED` и проверява за шампион. |
| **Factory, Builder & DAO** *(Създаващи / Арх.)* | `StrategyFactory`, `MatchBuilder`, `TeamDao`, `TournamentDao`, `MatchDao` | Избира стратегия по `TournamentFormat`, конструира свързаните мачове в дървото и изолира JDBC SQL достъпа от бизнес логиката. |

### 6.3. UML Клас диаграма — Домейн модел

```mermaid
classDiagram
  direction LR

  class BaseEntity {
    «abstract»
    #Integer id
    #OffsetDateTime createdAt
  }

  class Team {
    -String name
    -int foundedYear
    -String emblemUrl
    -String coachName
  }

  class Tournament {
    -String name
    -TournamentFormat format
    -TournamentStatus status
    -LocalDate startDate
    -Team winnerTeam
    +addTeam(Team team) void
    +confirm(TournamentFormatStrategy s) List~Match~
    +complete(Team champion) void
  }

  class TournamentParticipant {
    -Tournament tournament
    -Team team
    -ParticipationStatus status
    +activate() void
    +eliminate() void
    +crownChampion() void
  }

  class Match {
    -MatchStage stage
    -int roundNumber
    -int bracketPosition
    -OffsetDateTime matchDate
    -MatchStatus status
    -Integer homeScore
    -Integer awayScore
    -Integer penaltyHomeScore
    -Integer penaltyAwayScore
    -Integer nextMatchId
    -MatchSlot nextMatchSlot
    +recordResult(int h, int a, Integer ph, Integer pa) Team
    +assignSlot(Team team, MatchSlot slot) void
  }

  BaseEntity <|-- Team
  BaseEntity <|-- Tournament
  BaseEntity <|-- Match

  Tournament "1" *-- "0..*" TournamentParticipant : participants
  TournamentParticipant "0..*" --> "1" Team : team
  Tournament "1" *-- "0..*" Match : matches
  Match "0..*" --> "0..1" Team : home / away / winner
  Match "0..2" --> "0..1" Match : nextMatchId
```

### 6.4. UML Клас диаграма — Шаблони за дизайн

```mermaid
classDiagram
  direction TB

  class StrategyFactory {
    +getStrategy(TournamentFormat f) TournamentFormatStrategy
  }

  class TournamentFormatStrategy {
    «interface»
    +validateTeams(int count) void
    +generateMatches(Tournament t, List~Team~ teams) List~Match~
  }

  class KnockoutBracketStrategy {
    +validateTeams(int count) void
    +generateMatches(Tournament t, List~Team~ teams) List~Match~
  }

  class RoundRobinLeagueStrategy {
    +validateTeams(int count) void
    +generateMatches(Tournament t, List~Team~ teams) List~Match~
  }

  class TournamentState {
    «interface»
    +addParticipant(Tournament t, Team team) void
    +confirm(Tournament t) void
    +recordMatch(Tournament t, Match m) void
  }

  class DraftState
  class InProgressState
  class CompletedState

  class MatchResultObserver {
    «interface»
    +onMatchCompleted(Connection tx, Match m) void
  }

  class BracketProgressionListener {
    +onMatchCompleted(Connection tx, Match m) void
  }

  class TournamentCompletionListener {
    +onMatchCompleted(Connection tx, Match m) void
  }

  StrategyFactory ..> TournamentFormatStrategy : creates
  TournamentFormatStrategy <|.. KnockoutBracketStrategy
  TournamentFormatStrategy <|.. RoundRobinLeagueStrategy

  TournamentState <|.. DraftState
  TournamentState <|.. InProgressState
  TournamentState <|.. CompletedState

  MatchResultObserver <|.. BracketProgressionListener
  MatchResultObserver <|.. TournamentCompletionListener
```

---

## 7. Релационна база данни — PostgreSQL 18 модел (`db-curriculum-2026`)

Дизайнът на базата данни използва само концепции от учебната програма по Бази данни на PostgreSQL:
- **Уроци 01–04 (Релационен модел, релации, ключове и ограничения):** Тип `text` за свободен текст с `CHECK` ограничения за валидни стойности; M:N свързваща таблица `tournament_teams` със **съставен първичен ключ** `PRIMARY KEY (tournament_id, team_id)` и явни референтни действия (`ON DELETE CASCADE`, `ON DELETE RESTRICT`, `ON DELETE SET NULL`).
- **Урок 05 (Нормализация в 3NF / BCNF):** Таблицата `tournament_teams` не съхранява денормализирани броячи за победи, голове и точки (избягват се update аномалии).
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
  participant H as Java 20 HttpHandler
  participant S as Tournament / Match Service
  participant St as KnockoutBracketStrategy
  participant Obs as BracketProgressionListener
  participant DB as PostgreSQL 18 (JDBC DAO)

  Note over U,DB: Сценарий А: Потвърждаване на турнир и случаен жребий (Confirm)
  U->>H: POST /api/tournaments/{id}/confirm
  H->>S: confirmTournament(id)
  S->>DB: SELECT турнир (DRAFT) + участници (JOIN teams)
  S->>St: generateMatches(tournament, teams)
  St->>St: Collections.shuffle(teams) - случаен жребий
  St-->>S: Свързано дърво от мачове (QF -> SF -> Final)
  S->>DB: BEGIN -> INSERT matches -> UPDATE status IN_PROGRESS -> COMMIT
  S-->>H: TournamentDetailDTO (JSON)
  H-->>U: 200 OK (Визуализация на схемата)

  Note over U,DB: Сценарий Б: Приключване на мач и автоматично класиране напред
  U->>H: PATCH /api/matches/{matchId}/result
  H->>S: recordMatchResult(matchId, dto)
  S->>DB: SELECT мач (SCHEDULED) в SQL транзакция
  S->>S: match.recordResult() -> определя Победител и Загубил
  S->>Obs: onMatchCompleted(txConnection, match)
  Obs->>DB: UPDATE tournament_teams SET status = ELIMINATED (загубил)
  Obs->>DB: UPDATE matches SET home/away = победител за next_match_id
  Obs->>DB: COMMIT транзакция
  S-->>H: MatchResponseDTO (JSON)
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
| `PUT / DELETE` | `/api/teams/{id}` | Редакция на отбор / Изтриване на отбор (защитено чрез `ON DELETE RESTRICT`). |
| `GET / POST` | `/api/tournaments` | Списък с турнири / Създаване на нов турнир в чернова (`DRAFT`). |
| `POST` | `/api/tournaments/{id}/teams` | Избор на участващи отбори в `tournament_teams` за `DRAFT` турнир. |
| `POST` | `/api/tournaments/{id}/confirm` | Потвърждаване на турнира и генериране на мачовете на случаен принцип. |
| `GET` | `/api/tournaments/{id}/bracket` | Извличане на елиминационната схема или класирането от `VIEW league_standings`. |
| `PATCH` | `/api/matches/{id}/result` | Въвеждане на резултат в транзакция и автоматично обновяване на прогреса. |
