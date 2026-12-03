package gg.itzkatze.katze.mobarmy;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.ArrayList;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

class MobArmyMatchTest {
    @Test void bulkEditsMoveUpToTenEligibleMobsWithoutChangingOtherWavesOrTypes() {
        var match = match(2);
        var side = match.sides.getFirst();
        for (int i = 0; i < 13; i++) side.mobs.add(mob("drowned-" + i));
        var otherWave = mob("other-wave");
        otherWave.wave = 1;
        var otherType = mob("other-type");
        otherType.type = "ZOMBIE";
        side.mobs.addAll(List.of(otherWave, otherType));

        side.ready = true;
        assertTrue(match.allocate(side, "DROWNED", 0, true, 10));
        assertFalse(side.ready);
        assertEquals(10, side.mobs.stream().filter(mob -> mob.wave == 0).count());
        assertTrue(match.allocate(side, "DROWNED", 0, true, 10));
        assertEquals(13, side.mobs.stream().filter(mob -> mob.wave == 0).count());
        side.ready = true;
        assertFalse(match.allocate(side, "DROWNED", 0, true, 10));
        assertTrue(side.ready);

        assertTrue(match.allocate(side, "DROWNED", 0, false, 10));
        assertFalse(side.ready);
        assertEquals(3, side.mobs.stream().filter(mob -> mob.wave == 0).count());
        assertTrue(match.allocate(side, "DROWNED", 0, false, 10));
        assertEquals(0, side.mobs.stream().filter(mob -> mob.wave == 0).count());
        side.ready = true;
        assertFalse(match.allocate(side, "DROWNED", 0, false, 10));
        assertTrue(side.ready);
        assertEquals(1, otherWave.wave);
        assertEquals(-1, otherType.wave);
    }

    @Test void competingTeammateEditsCannotSpendTheSameKillTwice() {
        var match = match(2);
        var side = match.sides.getFirst();
        side.mobs.add(mob("drowned-trident"));
        assertTrue(match.allocate(side, "DROWNED", 0, true));
        assertFalse(match.allocate(side, "DROWNED", 1, true));
        assertFalse(match.allocate(side, "DROWNED", 2, false));
        assertEquals(1, side.mobs.size());
        assertTrue(match.allocate(side, "DROWNED", 0, false));
        assertTrue(match.allocate(side, "DROWNED", 2, true));
        assertEquals(2, side.mobs.getFirst().wave);
    }

    @Test void successfulEditsClearReadinessButStaleClicksDoNot() {
        var match = match(2);
        var side = match.sides.getFirst();
        side.mobs.add(mob("zombie"));
        assertFalse(match.toggleReady(side));
        assertTrue(side.ready);
        assertFalse(match.allocate(side, "missing", 0, true));
        assertTrue(side.ready);
        assertTrue(match.allocate(side, "DROWNED", 0, true));
        assertFalse(side.ready);
        assertFalse(match.toggleReady(match.sides.get(1)));
        assertTrue(match.toggleReady(side));
        match.phase = MobArmyMatch.Phase.COMBAT;
        assertFalse(match.allocate(side, "DROWNED", 0, false));
        assertFalse(match.toggleReady(side));
    }

    @Test void mobTypesShareOnePoolWhileIndividualEquipmentAndAttributesArePreserved() {
        var match = match(2);
        var side = match.sides.getFirst();
        var trident = mob("drowned-trident");
        trident.data = "trident-snapshot";
        var unarmed = mob("drowned-unarmed");
        unarmed.data = "unarmed-snapshot";
        side.mobs.addAll(List.of(trident, unarmed));

        assertEquals(1, side.mobsByType().size());
        assertEquals(List.of(trident, unarmed), side.mobsByType().get("DROWNED"));
        assertTrue(match.allocate(side, "DROWNED", 0, true));
        assertTrue(match.allocate(side, "DROWNED", 1, true));
        assertFalse(match.allocate(side, "DROWNED", 2, true));
        assertTrue(match.allocate(side, "DROWNED", 0, false));
        assertTrue(match.allocate(side, "DROWNED", 2, true));
        assertEquals(2, trident.wave);
        assertEquals(1, unarmed.wave);
        assertEquals("trident-snapshot", trident.data);
        assertEquals("unarmed-snapshot", unarmed.data);
    }

    @Test void resultLinksAndTeamLookupsUseMemberNames() {
        var match = match(2);
        var side = match.sides.getFirst();
        side.id = UUID.randomUUID().toString();
        side.members.clear();
        side.members.put(UUID.randomUUID(), "ItzKatze");
        side.members.put(UUID.randomUUID(), "SatinTrousers");

        assertEquals("/waves details ItzKatze", side.detailsCommand());
        assertSame(side, match.findSide("itzkatze"));
        assertSame(side, match.findSide("SATINTROUSERS"));
        assertNull(match.findSide("MissingPlayer"));
    }

    @Test void arenaRebuildingDoesNotCountAsCombatOrConsumeTheSpawnQueue() {
        var match = match(2);
        match.phase = MobArmyMatch.Phase.COMBAT;
        var side = match.sides.getFirst();
        side.preparing = true;
        side.queue.add(mob("drowned"));
        side.roofTicks.put(side.members.keySet().iterator().next(), 600L);
        for (int i = 0; i < 100; i++) {
            match.tickClock(side, true);
            assertNull(match.nextSpawn(side));
        }
        assertEquals(0, side.elapsedTicks);
        assertEquals(1, side.queue.size());
        assertEquals(600L, side.roofTicks.values().iterator().next());
        assertThrows(IllegalStateException.class, () -> match.advance(side));
    }

    @Test void threeTeamsFightSixWavesSkippingTheirOwnSets() {
        var match = match(3);
        match.phase = MobArmyMatch.Phase.COMBAT;
        var side = match.sides.get(1);
        assertEquals(List.of(match.sides.get(0), match.sides.get(2)), match.opponents(side));
        for (int wave = 0; wave < 6; wave++) {
            match.prepareWave(side);
            assertTrue(side.queue.isEmpty());
            assertEquals(wave / 3, side.opponent);
            assertEquals(wave % 3, side.wave);
            var progress = match.advance(side);
            assertEquals(wave == 5 ? MobArmyMatch.Progress.FINISHED : wave == 2 ? MobArmyMatch.Progress.OPPONENT : MobArmyMatch.Progress.WAVE, progress);
        }
        assertTrue(side.finished);
        assertThrows(IllegalStateException.class, () -> match.advance(side));
    }

    @Test void spawnQueueHasNoCapAndReleasesFivePerSecond() {
        var match = match(2);
        var side = match.sides.getFirst();
        var opponent = match.sides.get(1);
        for (int i = 0; i < 800; i++) { var mob = mob("rabbit"); mob.wave = 0; opponent.mobs.add(mob); }
        match.phase = MobArmyMatch.Phase.COMBAT;
        match.prepareWave(side);
        int spawned = 0;
        for (int tick = 0; tick < 20; tick++) if (match.nextSpawn(side) != null) spawned++;
        assertEquals(5, spawned);
        assertEquals(795, side.queue.size());
        assertThrows(IllegalStateException.class, () -> match.advance(side));
        side.queue.clear();
        side.live.put(UUID.randomUUID(), new MobArmyMatch.LiveMob("data", 0, 0, 0, 0, 0));
        assertThrows(IllegalStateException.class, () -> match.advance(side));
    }

    @Test void penaltiesPauseAndResetOnlyWhenAnOpponentSetEnds() {
        assertArrayEquals(new int[]{30, 60, 90, 120, 120, 120}, java.util.stream.IntStream.rangeClosed(1, 6).map(MobArmyMatch::penaltySeconds).toArray());
        assertEquals(120, MobArmyMatch.penaltySeconds(Integer.MAX_VALUE));
        var match = match(3);
        var side = match.sides.getFirst();
        UUID player = side.members.keySet().iterator().next();
        side.roofTicks.put(player, 600L);
        side.deaths.put(player, 1);
        match.phase = MobArmyMatch.Phase.COMBAT;
        match.tickClock(side, false);
        assertEquals(600, side.roofTicks.get(player));
        assertEquals(0, side.elapsedTicks);
        match.tickClock(side, true);
        assertEquals(599, side.roofTicks.get(player));
        assertEquals(1, side.elapsedTicks);
        match.advance(side);
        assertFalse(side.deaths.isEmpty());
        match.advance(side);
        match.advance(side);
        assertTrue(side.deaths.isEmpty());
        assertTrue(side.roofTicks.isEmpty());
        side.finished = true;
        match.tickClock(side, true);
        assertEquals(1, side.elapsedTicks);
    }

    @Test void lowestTimeWinsWithSharedVictoryAndDnfExcluded() {
        var match = match(3);
        for (var side : match.sides) { side.finished = true; side.elapsedTicks = 400; }
        match.sides.getFirst().forfeited = true;
        match.sides.getFirst().elapsedTicks = 0;
        assertEquals(List.of(match.sides.get(1), match.sides.get(2)), match.winners());
        match.sides.get(2).elapsedTicks++;
        assertEquals(List.of(match.sides.get(1)), match.winners());
    }

    @Test void snapshotRoundTripPreservesQueuesPenaltiesAndVariantAssignments() {
        var match = match(2);
        var side = match.sides.getFirst();
        var mob = mob("drowned-trident"); mob.wave = 2;
        side.mobs.add(mob);
        side.queue.add(mob);
        side.ready = true;
        side.roofTicks.put(side.members.keySet().iterator().next(), 123L);
        side.live.put(UUID.randomUUID(), new MobArmyMatch.LiveMob("full-entity", 10, 80, 12, 90, 20));
        side.summons.put(UUID.randomUUID(), "IRON_GOLEM");
        side.summonSpawns.put("IRON_GOLEM", 3);
        var gson = new Gson();
        var restored = gson.fromJson(gson.toJson(match), MobArmyMatch.class);
        restored.validate();
        assertEquals(match.id, restored.id);
        assertEquals(2, restored.sides.getFirst().mobs.getFirst().wave);
        assertEquals("full-entity", restored.sides.getFirst().live.values().iterator().next().data());
        assertEquals(side.roofTicks, restored.sides.getFirst().roofTicks);
        assertEquals(side.queue.getFirst().variant, restored.sides.getFirst().queue.getFirst().variant);
        assertEquals(List.of("IRON_GOLEM"), List.copyOf(restored.sides.getFirst().summons.values()));
        assertEquals(3, restored.sides.getFirst().summonSpawns.get("IRON_GOLEM").intValue());
        assertTrue(restored.sides.getFirst().ready);
    }

    @Test void summonAllowanceIsTenPerTypePerWaveWithoutRefundOnKill() {
        var match = match(2);
        match.phase = MobArmyMatch.Phase.COMBAT;
        var side = match.sides.getFirst();
        match.prepareWave(side);
        for (int i = 0; i < MobArmyMatch.SUMMON_LIMIT; i++) assertTrue(match.summon(side, UUID.randomUUID(), "IRON_GOLEM"));
        assertFalse(match.summon(side, UUID.randomUUID(), "IRON_GOLEM"));
        assertTrue(match.summon(side, UUID.randomUUID(), "SNOW_GOLEM"));
        assertEquals(MobArmyMatch.SUMMON_LIMIT, side.summonSpawns.get("IRON_GOLEM").intValue());
        side.summons.values().removeIf(type -> type.equals("IRON_GOLEM"));
        assertFalse(match.summon(side, UUID.randomUUID(), "IRON_GOLEM"));
        match.prepareWave(side);
        assertTrue(side.summons.isEmpty());
        assertTrue(side.summonSpawns.isEmpty());
        assertTrue(match.summon(side, UUID.randomUUID(), "IRON_GOLEM"));
    }

    @Test void summonsKeepTheWaveOpenUntilTheyAreGone() {
        var match = match(2);
        match.phase = MobArmyMatch.Phase.COMBAT;
        var side = match.sides.getFirst();
        match.prepareWave(side);
        assertTrue(match.waveComplete(side));
        UUID helper = UUID.randomUUID();
        assertTrue(match.summon(side, helper, "IRON_GOLEM"));
        assertFalse(match.waveComplete(side));
        assertThrows(IllegalStateException.class, () -> match.advance(side));
        side.summons.remove(helper);
        assertTrue(match.waveComplete(side));
        assertEquals(MobArmyMatch.Progress.WAVE, match.advance(side));
    }

    @Test void summonAllowanceDefaultsSurviveOlderSnapshots() {
        var match = match(2);
        JsonObject tree = new Gson().toJsonTree(match).getAsJsonObject();
        tree.getAsJsonArray("sides").forEach(entry -> {
            entry.getAsJsonObject().remove("summons");
            entry.getAsJsonObject().remove("summonSpawns");
        });
        MobArmyMatch restored = new Gson().fromJson(tree, MobArmyMatch.class);
        restored.validate();
        assertTrue(restored.sides.getFirst().summons.isEmpty());
        assertTrue(restored.sides.getFirst().summonSpawns.isEmpty());
    }

    @Test void invalidRecoveryCannotSilentlyStartFresh() {
        var match = match(2);
        match.sides.get(1).members.putAll(match.sides.getFirst().members);
        assertThrows(IllegalStateException.class, match::validate);
        match = match(2);
        match.phase = MobArmyMatch.Phase.COMBAT;
        assertThrows(IllegalStateException.class, match::validate);
    }

    @Test void deferredInitialAdmissionsSurviveRecovery() {
        MobArmyMatch match = match(2);
        match.sides.getFirst().players.clear();
        assertThrows(IllegalStateException.class, match::validate);
        match.deferredAdmissions = true;
        MobArmyMatch restored = new Gson().fromJson(new Gson().toJson(match), MobArmyMatch.class);
        restored.validate();
        assertTrue(restored.deferredAdmissions);
    }

    @Test void replaysKeepEveryTeamsRosterAcrossFarmingAndCombat() {
        var match = match(3);
        var participants = match.sides.stream().flatMap(side -> side.members.keySet().stream()).toList();
        for (var phase : MobArmyMatch.Phase.values()) {
            match.phase = phase;
            match.sides.getFirst().finished = true;
            match.sides.get(1).forfeited = true;
            assertEquals(participants, match.participants());
        }
    }

    @Test void combatReplaySourcesIncludeAllTeamsRegardlessOfDeathCooldownOrPreparation() {
        var match = match(3);
        var mobs = new ArrayList<UUID>();
        for (var side : match.sides) {
            UUID mob = UUID.randomUUID();
            mobs.add(mob);
            side.live.put(mob, new MobArmyMatch.LiveMob("mob", 1, 80, 1, 0, 0));
            side.roofTicks.put(side.members.keySet().iterator().next(), 600L);
        }
        match.sides.getFirst().preparing = true;
        match.phase = MobArmyMatch.Phase.COLLECTION;
        assertTrue(match.replayEntities(match.id).isEmpty());
        match.phase = MobArmyMatch.Phase.CONFIGURATION;
        assertTrue(match.replayEntities(match.id).isEmpty());
        match.phase = MobArmyMatch.Phase.COMBAT;
        assertEquals(mobs, match.replayEntities(match.id));
        assertTrue(match.replayEntities(UUID.randomUUID()).isEmpty());
        match.sides.getFirst().live.clear();
        match.sides.getFirst().finished = true;
        assertEquals(mobs.subList(1, 3), match.replayEntities(match.id));
        match.phase = MobArmyMatch.Phase.RESULTS;
        assertTrue(match.replayEntities(match.id).isEmpty());
    }

    private static MobArmyMatch match(int count) {
        var match = new MobArmyMatch();
        match.phase = MobArmyMatch.Phase.CONFIGURATION;
        for (int i = 0; i < count; i++) {
            var side = new MobArmyMatch.Side();
            side.id = "team-" + i;
            UUID uuid = UUID.randomUUID();
            side.members.put(uuid, "Player" + i);
            var loadout = new PlayerLoadout();
            loadout.inventorySize = 43;
            loadout.inventory = new ArrayList<>(Collections.nCopies(loadout.inventorySize, null));
            loadout.cursor = new ArrayList<>(Collections.nCopies(1, null));
            loadout.effects = List.of();
            loadout.world = "minecraft:overworld";
            loadout.health = 20;
            side.players.put(uuid, loadout);
            match.sides.add(side);
        }
        return match;
    }
    private static MobArmyMatch.CapturedMob mob(String variant) {
        var mob = new MobArmyMatch.CapturedMob(); mob.type = "DROWNED"; mob.variant = variant; mob.data = "entity-data"; return mob;
    }
}
