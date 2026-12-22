package bg.tues.goalgrid.domain.model;

import bg.tues.goalgrid.domain.exception.ValidationException;
import bg.tues.goalgrid.domain.state.DraftState;
import bg.tues.goalgrid.domain.state.TournamentState;
import bg.tues.goalgrid.domain.state.TournamentStateFactory;
import bg.tues.goalgrid.domain.strategy.TournamentFormatStrategy;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class Tournament {
    private Integer tournamentId;
    private String name;
    private final TournamentFormat format;
    private TournamentState state;
    private final LocalDate startDate;
    private Integer winnerTeamId;
    private final OffsetDateTime createdAt;
    private final List<TournamentParticipant> participants = new ArrayList<>();
    private final List<Match> matches = new ArrayList<>();

    public Tournament(
            Integer tournamentId,
            String name,
            TournamentFormat format,
            TournamentStatus status,
            LocalDate startDate,
            Integer winnerTeamId,
            OffsetDateTime createdAt
    ) {
        if (name == null || name.isBlank()) {
            throw new ValidationException("Името на турнира не може да бъде празно.");
        }
        if (format == null) {
            throw new ValidationException("Форматът на турнира е задължителен.");
        }
        if (startDate == null) {
            throw new ValidationException("Началната дата на турнира е задължителна.");
        }
        this.tournamentId = tournamentId;
        this.name = name.trim();
        this.format = format;
        this.state = TournamentStateFactory.fromStatus(status != null ? status : TournamentStatus.DRAFT);
        this.startDate = startDate;
        this.winnerTeamId = winnerTeamId;
        this.createdAt = createdAt != null ? createdAt : OffsetDateTime.now();
    }

    public static Tournament createDraft(String name, TournamentFormat format, LocalDate startDate) {
        return new Tournament(null, name, format, TournamentStatus.DRAFT, startDate, null, OffsetDateTime.now());
    }

    public void addParticipant(Team team) {
        if (team == null || team.getTeamId() == null) {
            throw new ValidationException("Невалиден отбор.");
        }
        state.addParticipant(this, team);
    }

    public void addParticipantInternal(Team team) {
        boolean alreadyAdded = participants.stream().anyMatch(p -> p.getTeamId() == team.getTeamId());
        if (alreadyAdded) {
            throw new ValidationException("Отборът '" + team.getName() + "' вече е добавен в турнира.");
        }
        int tid = this.tournamentId != null ? this.tournamentId : 0;
        participants.add(new TournamentParticipant(tid, team.getTeamId(), ParticipationStatus.REGISTERED));
    }

    public void removeParticipant(int teamId) {
        state.removeParticipant(this, teamId);
    }

    public void removeParticipantInternal(int teamId) {
        participants.removeIf(p -> p.getTeamId() == teamId);
    }

    public void ensureCanModifyParticipants() {
        if (state.getStatus() != TournamentStatus.DRAFT) {
            state.removeParticipant(this, -1);
        }
    }

    public void loadParticipants(List<TournamentParticipant> loaded) {
        this.participants.clear();
        if (loaded != null) {
            this.participants.addAll(loaded);
        }
    }

    public void loadMatches(List<Match> loaded) {
        this.matches.clear();
        if (loaded != null) {
            this.matches.addAll(loaded);
        }
    }

    public List<Match> confirm(TournamentFormatStrategy strategy, List<Team> teams) {
        if (strategy == null) {
            throw new ValidationException("Липсва стратегия за формат на турнира.");
        }
        if (strategy.getFormat() != this.format) {
            throw new ValidationException("Стратегията не съответства на формата на турнира: " + this.format);
        }
        return state.confirm(this, strategy, teams);
    }

    public void ensureCanRecordMatch() {
        state.ensureCanRecordMatch();
    }

    public void complete(int championTeamId) {
        state.complete(this, championTeamId);
    }

    public void transitionTo(TournamentState newState) {
        this.state = newState;
    }

    public void activateParticipants() {
        for (TournamentParticipant participant : participants) {
            participant.activate();
        }
    }

    public void setMatchesInternal(List<Match> generatedMatches) {
        this.matches.clear();
        this.matches.addAll(generatedMatches);
    }

    public void setWinnerTeamIdInternal(int championTeamId) {
        this.winnerTeamId = championTeamId;
    }

    public Integer getTournamentId() {
        return tournamentId;
    }

    public void setTournamentId(Integer tournamentId) {
        this.tournamentId = tournamentId;
    }

    public String getName() {
        return name;
    }

    public TournamentFormat getFormat() {
        return format;
    }

    public TournamentStatus getStatus() {
        return state.getStatus();
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public Integer getWinnerTeamId() {
        return winnerTeamId;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public List<TournamentParticipant> getParticipants() {
        return Collections.unmodifiableList(participants);
    }

    public List<Match> getMatches() {
        return Collections.unmodifiableList(matches);
    }

    public boolean isDraft() {
        return state instanceof DraftState;
    }
}
