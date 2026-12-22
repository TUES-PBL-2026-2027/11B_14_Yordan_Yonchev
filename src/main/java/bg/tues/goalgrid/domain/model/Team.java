package bg.tues.goalgrid.domain.model;

import bg.tues.goalgrid.domain.exception.ValidationException;

import java.time.OffsetDateTime;

public class Team {
    public static final int MIN_FOUNDED_YEAR = 1850;
    public static final int MAX_FOUNDED_YEAR = 2100;

    private Integer teamId;
    private String name;
    private int foundedYear;
    private String emblemUrl;
    private String coachName;
    private OffsetDateTime createdAt;

    public Team(Integer teamId, String name, int foundedYear, String emblemUrl, String coachName, OffsetDateTime createdAt) {
        this.teamId = teamId;
        updateDetails(name, foundedYear, emblemUrl, coachName);
        this.createdAt = createdAt != null ? createdAt : OffsetDateTime.now();
    }

    public static Team create(String name, int foundedYear, String emblemUrl, String coachName) {
        return new Team(null, name, foundedYear, emblemUrl, coachName, OffsetDateTime.now());
    }

    public void updateDetails(String name, int foundedYear, String emblemUrl, String coachName) {
        if (name == null || name.isBlank()) {
            throw new ValidationException("Името на отбора не може да бъде празно.");
        }
        if (foundedYear < MIN_FOUNDED_YEAR || foundedYear > MAX_FOUNDED_YEAR) {
            throw new ValidationException(
                    "Годината на създаване трябва да бъде между " + MIN_FOUNDED_YEAR + " и " + MAX_FOUNDED_YEAR + "."
            );
        }
        if (coachName == null || coachName.isBlank()) {
            throw new ValidationException("Името на треньора не може да бъде празно.");
        }
        this.name = name.trim();
        this.foundedYear = foundedYear;
        this.emblemUrl = normalizeEmblemUrl(emblemUrl);
        this.coachName = coachName.trim();
    }

    public void updateEmblemUrl(String emblemUrl) {
        this.emblemUrl = normalizeEmblemUrl(emblemUrl);
    }

    private String normalizeEmblemUrl(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        return url.trim();
    }

    public Integer getTeamId() {
        return teamId;
    }

    public void setTeamId(Integer teamId) {
        this.teamId = teamId;
    }

    public String getName() {
        return name;
    }

    public int getFoundedYear() {
        return foundedYear;
    }

    public String getEmblemUrl() {
        return emblemUrl;
    }

    public String getCoachName() {
        return coachName;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
