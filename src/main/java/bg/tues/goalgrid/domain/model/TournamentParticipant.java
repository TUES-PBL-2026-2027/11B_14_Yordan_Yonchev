package bg.tues.goalgrid.domain.model;

import bg.tues.goalgrid.domain.exception.InvalidStateException;

public class TournamentParticipant {
    private final int tournamentId;
    private final int teamId;
    private ParticipationStatus status;

    public TournamentParticipant(int tournamentId, int teamId, ParticipationStatus status) {
        this.tournamentId = tournamentId;
        this.teamId = teamId;
        this.status = status != null ? status : ParticipationStatus.REGISTERED;
    }

    public void activate() {
        if (this.status != ParticipationStatus.REGISTERED) {
            throw new InvalidStateException(
                    "Само регистриран отбор може да бъде активиран (текущ статус: " + status + ")."
            );
        }
        this.status = ParticipationStatus.ACTIVE;
    }

    public void eliminate() {
        if (this.status != ParticipationStatus.ACTIVE) {
            throw new InvalidStateException(
                    "Само активен отбор може да бъде елиминиран (текущ статус: " + status + ")."
            );
        }
        this.status = ParticipationStatus.ELIMINATED;
    }

    public void crownChampion() {
        if (this.status != ParticipationStatus.ACTIVE) {
            throw new InvalidStateException(
                    "Само активен отбор може да бъде обявен за шампион (текущ статус: " + status + ")."
            );
        }
        this.status = ParticipationStatus.CHAMPION;
    }

    public int getTournamentId() {
        return tournamentId;
    }

    public int getTeamId() {
        return teamId;
    }

    public ParticipationStatus getStatus() {
        return status;
    }
}
