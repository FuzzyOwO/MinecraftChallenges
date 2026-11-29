package gg.itzkatze.katze.luckyjump;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class LuckyJumpParticipant {

    private final UUID playerId;
    private final String name;
    private final String sideId;
    private final Set<UUID> raceIncidents = new HashSet<>();
    private final Set<UUID> arenaIncidents = new HashSet<>();
    private final Set<UUID> departures = new HashSet<>();
    private int checkpoints;
    private int lives;
    private int jumpFails;
    private int arenaDeaths;
    private int kills;
    private boolean finished;
    private boolean rewarded;
    private boolean forfeited;
    private UUID pendingReturn;

    LuckyJumpParticipant(UUID playerId, String name, String sideId) {
        this.playerId = playerId;
        this.name = name;
        this.sideId = sideId;
    }

    public UUID playerId() {return playerId;}

    public String name() {return name;}

    public String sideId() {return sideId;}

    public int checkpoints() {return checkpoints;}

    public int lives() {return lives;}

    public int jumpFails() {return jumpFails;}

    public int arenaDeaths() {return arenaDeaths;}

    public int kills() {return kills;}

    public boolean finished() {return finished;}

    public boolean rewarded() {return rewarded;}

    public boolean forfeited() {return forfeited;}

    public UUID pendingReturn() {return pendingReturn;}

    public boolean alive() {return lives > 0 && !forfeited;}

    State snapshot() {
        return new State(
                playerId, name, sideId, checkpoints, lives, jumpFails, arenaDeaths, kills, finished,
                rewarded, forfeited, pendingReturn, Set.copyOf(raceIncidents), Set.copyOf(arenaIncidents), Set.copyOf(departures)
        );
    }

    void restore(State state, int checkpointCount) {
        if (state.checkpoints() < 0 || state.checkpoints() > checkpointCount || state.lives() < 0 || state.lives() > 3
                || state.jumpFails() < 0 || state.arenaDeaths() < 0 || state.kills() < 0
                || state.rewarded() != state.finished() || (state.finished() && state.checkpoints() != checkpointCount)
                || (state.forfeited() && state.lives() != 0) || state.raceIncidents() == null || state.arenaIncidents() == null
                || state.departures() == null || (state.pendingReturn() != null && !state.departures().contains(state.pendingReturn()))) {
            throw new IllegalArgumentException("Invalid participant state");
        }
        checkpoints = state.checkpoints();
        lives = state.lives();
        jumpFails = state.jumpFails();
        arenaDeaths = state.arenaDeaths();
        kills = state.kills();
        finished = state.finished();
        rewarded = state.rewarded();
        forfeited = state.forfeited();
        pendingReturn = state.pendingReturn();
        raceIncidents.addAll(state.raceIncidents());
        arenaIncidents.addAll(state.arenaIncidents());
        departures.addAll(state.departures());
    }

    boolean checkpoint(int ordinal, int count) {
        if (finished || forfeited || ordinal != checkpoints + 1 || ordinal > count) return false;
        checkpoints = ordinal;
        return true;
    }

    boolean finish(int count) {
        if (finished || forfeited || checkpoints != count) return false;
        finished = true;
        rewarded = true;
        return true;
    }

    boolean raceFailure(UUID incidentId) {
        if (forfeited || !raceIncidents.add(incidentId)) return false;
        jumpFails++;
        return true;
    }

    boolean markReturn(UUID departureId) {
        if (forfeited || pendingReturn != null || !departures.add(departureId)) return false;
        pendingReturn = departureId;
        return true;
    }

    boolean completeReturn(UUID departureId) {
        if (forfeited || !departureId.equals(pendingReturn)) return false;
        pendingReturn = null;
        jumpFails++;
        return true;
    }

    void startCombat() {
        pendingReturn = null;
        lives = forfeited ? 0 : 3;
    }

    boolean arenaDeath(UUID incidentId) {
        if (!alive() || !arenaIncidents.add(incidentId)) return false;
        lives--;
        arenaDeaths++;
        return true;
    }

    void creditKill() {kills++;}

    boolean forfeit(UUID incidentId) {
        if (forfeited || (lives == 0 && arenaDeaths > 0) || !arenaIncidents.add(incidentId)) return false;
        forfeited = true;
        lives = 0;
        pendingReturn = null;
        return true;
    }

    public record State(UUID playerId, String name, String sideId, int checkpoints, int lives, int jumpFails,
                        int arenaDeaths, int kills, boolean finished, boolean rewarded, boolean forfeited,
                        UUID pendingReturn, Set<UUID> raceIncidents, Set<UUID> arenaIncidents, Set<UUID> departures) {}

}
