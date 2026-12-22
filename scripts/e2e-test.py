#!/usr/bin/env python3
"""Reusable end-to-end REST API test suite for GoalGrid (stdlib only).

Safe to run repeatedly against a non-empty database thanks to unique per-run
team name prefixes.
"""

from __future__ import annotations

import argparse
import json
import sys
import time
import urllib.error
import urllib.request
from typing import Any


def make_requester(base_url: str):
    base = base_url.rstrip("/")

    def req(method: str, path: str, body: dict[str, Any] | None = None) -> tuple[int, Any]:
        data = json.dumps(body).encode("utf-8") if body is not None else None
        headers = {"Content-Type": "application/json"} if body is not None else {}
        request = urllib.request.Request(base + path, data=data, headers=headers, method=method)
        try:
            with urllib.request.urlopen(request, timeout=15) as resp:
                raw = resp.read().decode("utf-8")
                return resp.status, json.loads(raw) if raw else None
        except urllib.error.HTTPError as err:
            raw = err.read().decode("utf-8")
            try:
                parsed = json.loads(raw) if raw else None
            except json.JSONDecodeError:
                parsed = raw
            return err.code, parsed

    return req


def main() -> int:
    parser = argparse.ArgumentParser(description="Run GoalGrid E2E REST API tests")
    parser.add_argument(
        "--base-url",
        default="http://localhost:8080",
        help="Base URL of the running GoalGrid backend (default: http://localhost:8080)",
    )
    args = parser.parse_args()

    req = make_requester(args.base_url)
    run_id = str(int(time.time() * 1000))

    # 1. Health check
    status, data = req("GET", "/api/health")
    assert status == 200 and data["status"] == "UP" and data["database"] == "UP", (status, data)
    print("PASS 1: GET /api/health ->", data)

    # 2. Teams CRUD + duplicate 409 + unused delete 204
    team_ids: list[int] = []
    team_names = [f"E2E_{run_id}_Team_{i}" for i in range(1, 6)]
    for i, name in enumerate(team_names, start=1):
        status, team = req(
            "POST",
            "/api/teams",
            {"name": name, "foundedYear": 1900 + i, "coachName": f"Coach {i}"},
        )
        assert status == 201, (status, team)
        team_ids.append(team["teamId"])

    status, dup = req(
        "POST",
        "/api/teams",
        {"name": team_names[0], "foundedYear": 1999, "coachName": "Dup Coach"},
    )
    assert status == 409, (status, dup)

    updated_name = f"{team_names[0]}_Updated"
    status, updated_team = req(
        "PUT",
        f"/api/teams/{team_ids[0]}",
        {
            "name": updated_name,
            "foundedYear": 1914,
            "emblemUrl": "https://example.com/emblem.png",
            "coachName": "Coach 1A",
        },
    )
    assert status == 200 and updated_team["name"] == updated_name, (status, updated_team)

    status, temp_team = req(
        "POST",
        "/api/teams",
        {"name": f"E2E_{run_id}_Temp", "foundedYear": 2020, "coachName": "Temp Coach"},
    )
    assert status == 201, (status, temp_team)
    status, _ = req("DELETE", f"/api/teams/{temp_team['teamId']}")
    assert status == 204, status
    print("PASS 2: Teams CRUD, duplicate name 409, unused team delete 204")

    # 3. 3-team KNOCKOUT draft selection warning
    status, tr3 = req(
        "POST",
        "/api/tournaments",
        {"name": f"E2E_{run_id}_TriKnockout", "format": "KNOCKOUT", "startDate": "2026-12-22"},
    )
    assert status == 201 and tr3["status"] == "DRAFT", (status, tr3)
    tid3 = tr3["tournamentId"]

    status, tr3 = req("POST", f"/api/tournaments/{tid3}/teams", {"teamIds": team_ids[:3]})
    assert status == 200, (status, tr3)
    ev = tr3["selectionEvaluation"]
    assert ev["oddTeamCount"] is True, ev
    assert ev["byeCount"] == 1, ev
    assert ev["targetBracketSize"] == 4, ev
    assert len(ev["warnings"]) == 1 and ev["warnings"][0]["code"] == "ODD_TEAM_COUNT_BYE", ev
    print("PASS 3: 3-team KNOCKOUT odd warning ->", ev["warnings"][0]["message"])

    # 4. Live warning endpoints
    status, w4 = req("GET", f"/api/tournaments/{tid3}/selection-warning?teamCount=4")
    assert status == 200 and len(w4["warnings"]) == 0, (status, w4)
    status, w3 = req("GET", f"/api/tournaments/{tid3}/selection-warning?teamCount=3")
    assert status == 200 and len(w3["warnings"]) == 1 and w3["byeCount"] == 1, (status, w3)

    status, vk5 = req("GET", "/api/tournaments/validate-selection?format=KNOCKOUT&teamCount=5")
    assert status == 200 and vk5["oddTeamCount"] is True and vk5["byeCount"] == 3 and vk5["targetBracketSize"] == 8, (
        status,
        vk5,
    )
    status, vl5 = req("GET", "/api/tournaments/validate-selection?format=LEAGUE&teamCount=5")
    assert status == 200 and len(vl5["warnings"]) == 0 and vl5["byeCount"] == 0, (status, vl5)
    print("PASS 4: Live selection-warning & validate-selection endpoints")

    # Deleting a team that belongs to a tournament must fail with 409 (ON DELETE RESTRICT)
    status, err = req("DELETE", f"/api/teams/{team_ids[0]}")
    assert status == 409, (status, err)
    print("PASS 5: Deleting team in tournament -> 409")

    # 5. Confirm & play 3-team KNOCKOUT with bye through completion
    status, tr3c = req("POST", f"/api/tournaments/{tid3}/confirm")
    assert status == 200 and tr3c["status"] == "IN_PROGRESS", (status, tr3c)
    matches = tr3c["matches"]
    assert len(matches) == 2, matches
    sf, fin = matches[0], matches[1]
    assert sf["stage"] == "SEMI_FINAL" and sf["status"] == "SCHEDULED", sf
    assert fin["stage"] == "FINAL" and fin["status"] == "PENDING_TEAMS", fin
    assert fin["hasByeSlot"] is True and fin["awayTeamId"] is not None, fin

    status, sf_done = req(
        "PATCH",
        f"/api/matches/{sf['matchId']}/result",
        {"homeScore": 2, "awayScore": 1},
    )
    assert status == 200 and sf_done["status"] == "FINISHED", (status, sf_done)

    status, br3 = req("GET", f"/api/tournaments/{tid3}/bracket")
    assert status == 200, (status, br3)
    fin_ready = br3["matches"][1]
    assert fin_ready["status"] == "SCHEDULED", fin_ready
    assert fin_ready["homeTeamId"] == sf_done["winnerTeamId"], fin_ready

    # Draw without penalties must return 400
    status, err = req(
        "PATCH",
        f"/api/matches/{fin_ready['matchId']}/result",
        {"homeScore": 1, "awayScore": 1},
    )
    assert status == 400, (status, err)

    # Draw with penalties succeeds and completes tournament
    status, fin_done = req(
        "PATCH",
        f"/api/matches/{fin_ready['matchId']}/result",
        {"homeScore": 1, "awayScore": 1, "penaltyHomeScore": 4, "penaltyAwayScore": 5},
    )
    assert status == 200 and fin_done["winnerTeamId"] == fin_ready["awayTeamId"], (status, fin_done)

    status, br3_done = req("GET", f"/api/tournaments/{tid3}/bracket")
    assert status == 200 and br3_done["status"] == "COMPLETED", (status, br3_done)
    assert br3_done["winnerTeamId"] == fin_ready["awayTeamId"], br3_done
    print("PASS 6: 3-team KNOCKOUT with bye COMPLETED, champion:", br3_done["winnerTeamName"])

    # 6. 5-team KNOCKOUT bracket generation in PostgreSQL 18
    status, tr5 = req(
        "POST",
        "/api/tournaments",
        {"name": f"E2E_{run_id}_FiveKnockout", "format": "KNOCKOUT", "startDate": "2026-12-23"},
    )
    assert status == 201, (status, tr5)
    tid5 = tr5["tournamentId"]
    status, _ = req("POST", f"/api/tournaments/{tid5}/teams", {"teamIds": team_ids})
    assert status == 200
    status, tr5c = req("POST", f"/api/tournaments/{tid5}/confirm")
    assert status == 200 and len(tr5c["matches"]) == 4, (status, tr5c)
    statuses = [m["status"] for m in tr5c["matches"]]
    assert statuses == ["SCHEDULED", "PENDING_TEAMS", "SCHEDULED", "PENDING_TEAMS"], statuses
    print("PASS 7: 5-team KNOCKOUT bracket statuses:", statuses)

    # 7. 3-team LEAGUE lifecycle & VIEW league_standings verification
    status, lg = req(
        "POST",
        "/api/tournaments",
        {"name": f"E2E_{run_id}_League", "format": "LEAGUE", "startDate": "2026-12-24"},
    )
    assert status == 201, (status, lg)
    lg_id = lg["tournamentId"]
    status, _ = req("POST", f"/api/tournaments/{lg_id}/teams", {"teamIds": team_ids[:3]})
    assert status == 200
    status, lg_c = req("POST", f"/api/tournaments/{lg_id}/confirm")
    assert status == 200 and len(lg_c["matches"]) == 3, (status, lg_c)

    ms = lg_c["matches"]
    results = [
        {"homeScore": 3, "awayScore": 0},
        {"homeScore": 1, "awayScore": 1},
        {"homeScore": 0, "awayScore": 1},
    ]
    for match, payload in zip(ms, results):
        status, res = req("PATCH", f"/api/matches/{match['matchId']}/result", payload)
        assert status == 200 and res["status"] == "FINISHED", (status, res)

    status, lg_br = req("GET", f"/api/tournaments/{lg_id}/bracket")
    assert status == 200 and lg_br["status"] == "COMPLETED", (status, lg_br)
    standings = lg_br["standings"]
    assert len(standings) == 3, standings
    assert standings[0]["position"] == 1, standings
    assert lg_br["winnerTeamId"] == standings[0]["teamId"], lg_br
    print(
        "PASS 8: 3-team LEAGUE VIEW league_standings ->",
        [(row["position"], row["teamName"], row["points"], row["goalDiff"]) for row in standings],
    )
    print("ALL GOALGRID E2E TESTS PASSED!")
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except AssertionError as exc:
        print(f"E2E ASSERTION FAILED: {exc}", file=sys.stderr)
        sys.exit(1)
