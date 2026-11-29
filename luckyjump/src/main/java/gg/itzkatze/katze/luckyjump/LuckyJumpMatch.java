package gg.itzkatze.katze.luckyjump;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public final class LuckyJumpMatch {

    public static final int RACE_TICKS = 12000;
    public static final int FINISH_TICKS = 600;
    public static final int BATTLE_TICKS = 12000;
    private final UUID roundId;
    private final int checkpointCount;
    private final Map<UUID, LuckyJumpParticipant> participants = new LinkedHashMap<>();
    private final Set<UUID> pendingFinisherRewards = new LinkedHashSet<>();
    private Phase phase = Phase.PREPARING;
    private int phaseGeneration;
    private int raceTicks;
    private long activeTicks;
    private boolean resultsEmitted;
    private int firstFinishTick = -1;
    private boolean timeoutResolved;
    private String timeoutWinnerSide;

    public LuckyJumpMatch(UUID roundId, List<RosterEntry> roster, int checkpointCount) {
        this.roundId = Objects.requireNonNull(roundId, "roundId");
        if (checkpointCount < 0) throw new IllegalArgumentException("Negative checkpoint count");
        this.checkpointCount = checkpointCount;
        Objects.requireNonNull(roster, "roster");
        if (roster.isEmpty()) throw new IllegalArgumentException("Empty roster");
        for (RosterEntry entry : roster) {
            Objects.requireNonNull(entry, "roster entry");
            LuckyJumpParticipant participant = new LuckyJumpParticipant(entry.playerId(), entry.name(), entry.sideId());
            if (participants.putIfAbsent(entry.playerId(), participant) != null) throw new IllegalArgumentException("Duplicate participant");
        }
    }

    public static LuckyJumpMatch restore(State state) {
        Objects.requireNonNull(state, "state");
        if (state.roundId() == null || state.phase() == null || state.participants() == null || state.pendingFinisherRewards() == null
                || state.phaseGeneration() < 0 || state.raceTicks() < 0 || state.raceTicks() > RACE_TICKS
                || state.activeTicks() < state.raceTicks() || state.firstFinishTick() < -1 || state.firstFinishTick() > state.raceTicks()
                || (state.phase() == Phase.FINISH_COUNTDOWN && state.firstFinishTick() < 0)
                || (state.resultsEmitted() && state.phase() != Phase.RESULTS)) throw new IllegalArgumentException("Invalid match state");
        List<RosterEntry> roster = state.participants().stream().map(p -> new RosterEntry(p.playerId(), p.name(), p.sideId())).toList();
        LuckyJumpMatch result = new LuckyJumpMatch(state.roundId(), roster, state.checkpointCount());
        for (LuckyJumpParticipant.State participant : state.participants()) result.participant(participant.playerId()).restore(participant, state.checkpointCount());
        for (UUID id : state.pendingFinisherRewards()) {
            LuckyJumpParticipant participant = result.participant(id);
            if (participant == null || !participant.rewarded()) throw new IllegalArgumentException("Invalid pending finisher reward");
        }
        result.phase = state.phase();
        result.phaseGeneration = state.phaseGeneration();
        result.raceTicks = state.raceTicks();
        result.activeTicks = state.activeTicks();
        result.firstFinishTick = state.firstFinishTick();
        result.pendingFinisherRewards.addAll(state.pendingFinisherRewards());
        result.resultsEmitted = state.resultsEmitted();
        result.timeoutResolved = state.timeoutResolved();
        result.timeoutWinnerSide = state.timeoutWinnerSide();
        if (result.timeoutWinnerSide != null && (!result.timeoutResolved || result.participants.values().stream().noneMatch(p -> p.sideId().equals(result.timeoutWinnerSide)))) throw new IllegalArgumentException("Invalid timeout winner");
        return result;
    }

    public State snapshot() {
        return new State(
                roundId, checkpointCount, participants.values().stream().map(LuckyJumpParticipant::snapshot).toList(),
                phase, phaseGeneration, raceTicks, activeTicks, firstFinishTick, Set.copyOf(pendingFinisherRewards), resultsEmitted, timeoutResolved, timeoutWinnerSide
        );
    }

    public UUID roundId() {return roundId;}

    public Phase phase() {return phase;}

    public int phaseGeneration() {return phaseGeneration;}

    public int raceTicks() {return raceTicks;}

    public long activeTicks() {return activeTicks;}

    public boolean resultsEmitted() {return resultsEmitted;}

    public boolean markResultsEmitted() {
        if (phase != Phase.RESULTS || resultsEmitted) return false;
        resultsEmitted = true;
        return true;
    }

    public int checkpointCount() {return checkpointCount;}

    public int firstFinishTick() {return firstFinishTick;}

    public int remainingRaceTicks() {return Math.max(0, RACE_TICKS - raceTicks);}

    public int remainingBattleTicks() {return (int) Math.max(0, BATTLE_TICKS - (activeTicks - raceTicks));}

    public int remainingCombatTicks() {
        return firstFinishTick < 0 ? remainingRaceTicks() : Math.max(0, Math.min(RACE_TICKS, firstFinishTick + FINISH_TICKS) - raceTicks);
    }

    public List<LuckyJumpParticipant> participants() {return List.copyOf(participants.values());}

    public LuckyJumpParticipant participant(UUID playerId) {return participants.get(playerId);}

    public Set<UUID> pendingFinisherRewards() {return Set.copyOf(pendingFinisherRewards);}

    public boolean acknowledgeFinisherReward(UUID playerId) {return pendingFinisherRewards.remove(playerId);}

    public void ready() {
        if (phase != Phase.PREPARING) throw new IllegalStateException("Match is not preparing");
        transition(Phase.RACING);
    }

    public void tick(boolean running) {
        if (!running || (!racing() && phase != Phase.COMBAT)) return;
        activeTicks++;
        if (!racing()) return;
        raceTicks++;
        if (raceTicks >= RACE_TICKS || (firstFinishTick >= 0 && raceTicks - firstFinishTick >= FINISH_TICKS)) {
            for (LuckyJumpParticipant participant : participants.values()) participant.startCombat();
            transition(Phase.COMBAT);
        }
    }

    public boolean checkpoint(UUID playerId, int ordinal) {
        LuckyJumpParticipant participant = participants.get(playerId);
        return racing() && participant != null && participant.checkpoint(ordinal, checkpointCount);
    }

    public boolean finish(UUID playerId) {
        LuckyJumpParticipant participant = participants.get(playerId);
        if (!racing() || participant == null || !participant.finish(checkpointCount)) return false;
        pendingFinisherRewards.add(playerId);
        if (firstFinishTick < 0) {
            firstFinishTick = raceTicks;
            transition(Phase.FINISH_COUNTDOWN);
        }
        return true;
    }

    public boolean raceFailure(UUID playerId, UUID incidentId) {
        Objects.requireNonNull(incidentId, "incidentId");
        LuckyJumpParticipant participant = participants.get(playerId);
        return racing() && participant != null && participant.raceFailure(incidentId);
    }

    public boolean markReturn(UUID playerId, UUID departureId) {
        Objects.requireNonNull(departureId, "departureId");
        LuckyJumpParticipant participant = participants.get(playerId);
        return racing() && participant != null && participant.markReturn(departureId);
    }

    public boolean completeReturn(UUID playerId, UUID departureId) {
        Objects.requireNonNull(departureId, "departureId");
        LuckyJumpParticipant participant = participants.get(playerId);
        return racing() && participant != null && participant.completeReturn(departureId);
    }

    public boolean arenaDeath(UUID playerId, UUID incidentId, UUID killerId) {
        Objects.requireNonNull(incidentId, "incidentId");
        LuckyJumpParticipant victim = participants.get(playerId);
        if (phase != Phase.COMBAT || victim == null || !victim.arenaDeath(incidentId)) return false;
        LuckyJumpParticipant killer = participants.get(killerId);
        if (killer != null && killer != victim && !killer.sideId().equals(victim.sideId())) killer.creditKill();
        return true;
    }

    public boolean forfeit(UUID playerId, UUID incidentId) {
        Objects.requireNonNull(incidentId, "incidentId");
        LuckyJumpParticipant participant = participants.get(playerId);
        return (racing() || phase == Phase.COMBAT) && participant != null && participant.forfeit(incidentId);
    }

    public Outcome evaluateOutcome() {
        if (phase != Phase.COMBAT && phase != Phase.RESULTS) return new Outcome(Outcome.Status.ONGOING, null);
        if (timeoutResolved) return timeoutWinnerSide == null ? new Outcome(Outcome.Status.DRAW, null) : new Outcome(Outcome.Status.WINNER, timeoutWinnerSide);
        Set<String> sides = new LinkedHashSet<>();
        for (LuckyJumpParticipant participant : participants.values()) if (participant.alive()) sides.add(participant.sideId());
        if (sides.isEmpty()) return new Outcome(Outcome.Status.DRAW, null);
        if (sides.size() == 1) return new Outcome(Outcome.Status.WINNER, sides.iterator().next());
        return new Outcome(Outcome.Status.ONGOING, null);
    }

    public boolean resolveTimeout(UUID closest) {
        if (phase != Phase.COMBAT || remainingBattleTicks() > 0 || timeoutResolved || evaluateOutcome().status() != Outcome.Status.ONGOING) return false;
        LuckyJumpParticipant winner = participants.get(closest);
        if (closest != null && (winner == null || !winner.alive())) return false;
        timeoutResolved = true;
        timeoutWinnerSide = winner == null ? null : winner.sideId();
        return true;
    }

    public boolean finishResults() {
        if (phase != Phase.COMBAT || evaluateOutcome().status() == Outcome.Status.ONGOING) return false;
        transition(Phase.RESULTS);
        return true;
    }

    private boolean racing() {return phase == Phase.RACING || phase == Phase.FINISH_COUNTDOWN;}

    private void transition(Phase next) {
        phase = next;
        phaseGeneration++;
    }

    public enum Phase {
        PREPARING,
        RACING,
        FINISH_COUNTDOWN,
        COMBAT,
        RESULTS
    }

    public record RosterEntry(UUID playerId, String name, String sideId) {

        public RosterEntry {
            Objects.requireNonNull(playerId, "playerId");
            Objects.requireNonNull(name, "name");
            if (sideId == null || sideId.isBlank()) sideId = playerId.toString();
        }

    }

    public record Outcome(Status status, String winningSideId) {

        public enum Status {
            ONGOING,
            WINNER,
            DRAW
        }

    }

    public record State(UUID roundId, int checkpointCount, List<LuckyJumpParticipant.State> participants,
                        Phase phase, int phaseGeneration, int raceTicks, long activeTicks, int firstFinishTick,
                        Set<UUID> pendingFinisherRewards, boolean resultsEmitted, boolean timeoutResolved, String timeoutWinnerSide) {}

}
