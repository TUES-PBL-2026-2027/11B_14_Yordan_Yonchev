package bg.tues.goalgrid.domain.model;

import bg.tues.goalgrid.domain.exception.InvalidStateException;
import bg.tues.goalgrid.domain.exception.ValidationException;

import java.time.OffsetDateTime;
import java.util.Objects;

public class Match {
    private Integer matchId;
    private final int tournamentId;
    private final MatchStage stage;
    private final int roundNumber;
    private final int bracketPosition;
    private Integer homeTeamId;
    private Integer awayTeamId;
    private final OffsetDateTime matchDate;
    private MatchStatus status;
    private Integer homeScore;
    private Integer awayScore;
    private Integer penaltyHomeScore;
    private Integer penaltyAwayScore;
    private Integer winnerTeamId;
    private Integer nextMatchId;
    private MatchSlot nextMatchSlot;
    private Match nextMatchRef;

    public Match(
            Integer matchId,
            int tournamentId,
            MatchStage stage,
            int roundNumber,
            int bracketPosition,
            Integer homeTeamId,
            Integer awayTeamId,
            OffsetDateTime matchDate,
            MatchStatus status,
            Integer homeScore,
            Integer awayScore,
            Integer penaltyHomeScore,
            Integer penaltyAwayScore,
            Integer winnerTeamId,
            Integer nextMatchId,
            MatchSlot nextMatchSlot
    ) {
        if (stage == null) {
            throw new ValidationException("Фазата на мача е задължителна.");
        }
        if (roundNumber < 1) {
            throw new ValidationException("Номерът на кръга трябва да е поне 1.");
        }
        if (bracketPosition < 1) {
            throw new ValidationException("Позицията в схемата трябва да е поне 1.");
        }
        if (matchDate == null) {
            throw new ValidationException("Датата на мача е задължителна.");
        }
        if (homeTeamId != null && awayTeamId != null && homeTeamId.equals(awayTeamId)) {
            throw new ValidationException("Един отбор не може да играе срещу самия себе си.");
        }
        this.matchId = matchId;
        this.tournamentId = tournamentId;
        this.stage = stage;
        this.roundNumber = roundNumber;
        this.bracketPosition = bracketPosition;
        this.homeTeamId = homeTeamId;
        this.awayTeamId = awayTeamId;
        this.matchDate = matchDate;
        this.status = status != null ? status : determineInitialStatus(homeTeamId, awayTeamId);
        this.homeScore = homeScore;
        this.awayScore = awayScore;
        this.penaltyHomeScore = penaltyHomeScore;
        this.penaltyAwayScore = penaltyAwayScore;
        this.winnerTeamId = winnerTeamId;
        this.nextMatchId = nextMatchId;
        this.nextMatchSlot = nextMatchSlot;
    }

    public static Match createPendingSlot(
            int tournamentId,
            MatchStage stage,
            int roundNumber,
            int bracketPosition,
            OffsetDateTime matchDate
    ) {
        return new Match(
                null, tournamentId, stage, roundNumber, bracketPosition,
                null, null, matchDate, MatchStatus.PENDING_TEAMS,
                null, null, null, null, null, null, null
        );
    }

    public static Match createScheduled(
            int tournamentId,
            MatchStage stage,
            int roundNumber,
            int bracketPosition,
            int homeTeamId,
            int awayTeamId,
            OffsetDateTime matchDate
    ) {
        return new Match(
                null, tournamentId, stage, roundNumber, bracketPosition,
                homeTeamId, awayTeamId, matchDate, MatchStatus.SCHEDULED,
                null, null, null, null, null, null, null
        );
    }

    private static MatchStatus determineInitialStatus(Integer homeTeamId, Integer awayTeamId) {
        return (homeTeamId != null && awayTeamId != null) ? MatchStatus.SCHEDULED : MatchStatus.PENDING_TEAMS;
    }

    public void linkNextMatch(Match nextMatch, MatchSlot slot) {
        if (nextMatch == null || slot == null) {
            throw new ValidationException("Следващият мач и позицията (HOME/AWAY) са задължителни.");
        }
        if (nextMatch == this) {
            throw new ValidationException("Мач не може да сочи към себе си.");
        }
        this.nextMatchRef = nextMatch;
        this.nextMatchId = nextMatch.getMatchId();
        this.nextMatchSlot = slot;
    }

    public void resolveNextMatchIdFromRef() {
        if (this.nextMatchRef != null) {
            if (this.nextMatchRef.getMatchId() == null) {
                throw new InvalidStateException("Следващият мач все още няма записан идентификатор.");
            }
            this.nextMatchId = this.nextMatchRef.getMatchId();
        }
    }

    public void assignTeamToSlot(int teamId, MatchSlot slot) {
        if (slot == null) {
            throw new ValidationException("Позицията за записване (HOME/AWAY) е задължителна.");
        }
        if (this.status == MatchStatus.FINISHED) {
            throw new InvalidStateException("Не може да се добавя отбор в вече приключен мач.");
        }
        if (slot == MatchSlot.HOME) {
            if (this.homeTeamId != null) {
                throw new InvalidStateException("Позицията HOME вече е заета.");
            }
            if (Objects.equals(this.awayTeamId, teamId)) {
                throw new ValidationException("Един отбор не може да играе срещу самия себе си.");
            }
            this.homeTeamId = teamId;
        } else {
            if (this.awayTeamId != null) {
                throw new InvalidStateException("Позицията AWAY вече е заета.");
            }
            if (Objects.equals(this.homeTeamId, teamId)) {
                throw new ValidationException("Един отбор не може да играе срещу самия себе си.");
            }
            this.awayTeamId = teamId;
        }

        if (this.homeTeamId != null && this.awayTeamId != null) {
            this.status = MatchStatus.SCHEDULED;
        }
    }

    public void recordResult(
            int homeScore,
            int awayScore,
            Integer penaltyHomeScore,
            Integer penaltyAwayScore,
            boolean drawAllowed
    ) {
        if (this.status != MatchStatus.SCHEDULED) {
            throw new InvalidStateException(
                    "Резултат може да се запише само за насрочен мач (SCHEDULED). Текущ статус: " + this.status
            );
        }
        if (homeScore < 0 || awayScore < 0) {
            throw new ValidationException("Головете не могат да бъдат отрицателни.");
        }

        boolean hasPenalties = penaltyHomeScore != null || penaltyAwayScore != null;
        if (hasPenalties) {
            if (penaltyHomeScore == null || penaltyAwayScore == null) {
                throw new ValidationException("Трябва да бъдат въведени головете от дузпи и за двата отбора.");
            }
            if (penaltyHomeScore < 0 || penaltyAwayScore < 0) {
                throw new ValidationException("Головете от дузпи не могат да бъдат отрицателни.");
            }
            if (drawAllowed) {
                throw new ValidationException("Дузпи не се допускат в турнир тип лига.");
            }
            if (homeScore != awayScore) {
                throw new ValidationException("Дузпи се въвеждат само при равенство в редовното време.");
            }
            if (penaltyHomeScore.equals(penaltyAwayScore)) {
                throw new ValidationException("Резултатът от дузпи не може да бъде равен.");
            }
        }

        if (homeScore == awayScore && !drawAllowed && !hasPenalties) {
            throw new ValidationException("При равенство в елиминационен мач трябва да се въведе резултат от дузпи.");
        }

        this.homeScore = homeScore;
        this.awayScore = awayScore;
        this.penaltyHomeScore = penaltyHomeScore;
        this.penaltyAwayScore = penaltyAwayScore;

        if (homeScore > awayScore) {
            this.winnerTeamId = this.homeTeamId;
        } else if (awayScore > homeScore) {
            this.winnerTeamId = this.awayTeamId;
        } else if (hasPenalties) {
            this.winnerTeamId = penaltyHomeScore > penaltyAwayScore ? this.homeTeamId : this.awayTeamId;
        } else {
            this.winnerTeamId = null;
        }

        this.status = MatchStatus.FINISHED;
    }

    public Integer getLoserTeamId() {
        if (this.winnerTeamId == null || this.homeTeamId == null || this.awayTeamId == null) {
            return null;
        }
        return this.winnerTeamId.equals(this.homeTeamId) ? this.awayTeamId : this.homeTeamId;
    }

    public boolean isKnockoutMatch() {
        return this.stage != MatchStage.LEAGUE_ROUND;
    }

    public boolean hasByeSlotWaiting() {
        return this.status == MatchStatus.PENDING_TEAMS
                && ((this.homeTeamId != null) ^ (this.awayTeamId != null));
    }

    public Integer getMatchId() {
        return matchId;
    }

    public void setMatchId(Integer matchId) {
        this.matchId = matchId;
    }

    public int getTournamentId() {
        return tournamentId;
    }

    public MatchStage getStage() {
        return stage;
    }

    public int getRoundNumber() {
        return roundNumber;
    }

    public int getBracketPosition() {
        return bracketPosition;
    }

    public Integer getHomeTeamId() {
        return homeTeamId;
    }

    public Integer getAwayTeamId() {
        return awayTeamId;
    }

    public OffsetDateTime getMatchDate() {
        return matchDate;
    }

    public MatchStatus getStatus() {
        return status;
    }

    public Integer getHomeScore() {
        return homeScore;
    }

    public Integer getAwayScore() {
        return awayScore;
    }

    public Integer getPenaltyHomeScore() {
        return penaltyHomeScore;
    }

    public Integer getPenaltyAwayScore() {
        return penaltyAwayScore;
    }

    public Integer getWinnerTeamId() {
        return winnerTeamId;
    }

    public Integer getNextMatchId() {
        return nextMatchId;
    }

    public MatchSlot getNextMatchSlot() {
        return nextMatchSlot;
    }

    public Match getNextMatchRef() {
        return nextMatchRef;
    }
}
