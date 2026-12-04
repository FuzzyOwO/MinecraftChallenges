package gg.itzkatze.katze.luckyjump.world;

import gg.itzkatze.katze.KatzeGames;
import gg.itzkatze.katze.game.GameWorldDirectory;
import gg.itzkatze.katze.game.GameWorldManager;
import gg.itzkatze.katze.game.VoidGenerator;
import gg.itzkatze.katze.luckyjump.arena.ArenaDefinition;
import gg.itzkatze.katze.luckyjump.course.CoursePlan;
import gg.itzkatze.katze.luckyjump.course.ModuleDefinition.Point;
import gg.itzkatze.katze.schematic.SpongeSchematic;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.structure.Mirror;
import org.bukkit.block.structure.StructureRotation;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.entity.Player;
import org.bukkit.structure.Structure;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

public final class LuckyJumpWorlds {

    public static final int BLOCKS_PER_TICK = 4096;
    public static final long MAX_VOLUME = 32_000_000;
    private static final int WALL_MARGIN = 16;
    private static final int MIN_BUILD_HEIGHT = -64;
    private static final int MAX_BUILD_HEIGHT = 320;
    private static final UUID COURSE_COORDINATES = new UUID(0, 0);
    private final Map<UUID, World> lanes = new LinkedHashMap<>();
    private final Map<UUID, Integer> laneOffsets = new LinkedHashMap<>();
    private final List<NamespacedKey> owned = new ArrayList<>();
    private final Map<String, BlockData> states = new HashMap<>();
    private final Set<String> pinned = new HashSet<>();
    private final List<Build> builds = new ArrayList<>();
    private World arenaWorld;
    private CoursePlan course;
    private ArenaDefinition arena;
    private BukkitTask task;
    private boolean ready;
    private long generation;
    private IncrementalBuilder builder;

    public static void validate(CoursePlan course, int participants, ArenaDefinition arena) {
        Objects.requireNonNull(course);
        Objects.requireNonNull(arena);
        arena.requireCapacity(participants);
        long volume = volume(arena.schematic());
        for (CoursePlan.Placement placement : course.placements()) {
            volume = Math.addExact(volume, Math.multiplyExact(volume(placement.module().schematic()), participants));
        }
        long wallLength = (long) course.maximum().z() - course.minimum().z() + 1 + 2 * WALL_MARGIN;
        volume = Math.addExact(volume, wallLength * (MAX_BUILD_HEIGHT - MIN_BUILD_HEIGHT) * Math.max(0, participants - 1));
        if (volume > MAX_VOLUME) throw new IllegalArgumentException("Combined paste volume exceeds " + MAX_VOLUME + " blocks");
        if (course.minimum().y() < MIN_BUILD_HEIGHT || course.maximum().y() >= MAX_BUILD_HEIGHT
                || arena.origin().y() < MIN_BUILD_HEIGHT || (long) arena.origin().y() + arena.schematic().height() > MAX_BUILD_HEIGHT) {
            throw new IllegalArgumentException("Course or arena exceeds world height");
        }
    }

    public static int laneOffset(CoursePlan course, int index) {
        return laneOffset(course, index, 25);
    }

    private static int laneOffset(CoursePlan course, int index, int airBlocks) {
        if (index < 0) throw new IllegalArgumentException("Negative lane index");
        return Math.multiplyExact(index, Math.addExact(Math.subtractExact(course.maximum().x(), course.minimum().x()), airBlocks + 1));
    }

    static int restoredLaneOffset(CoursePlan course, int index, Path worldDirectory) {
        int gap = Files.exists(worldDirectory.resolve("luckyjump-lane-gap-25")) ? 25 : 8;
        return laneOffset(course, index, gap);
    }

    private static long volume(SpongeSchematic schematic) {
        return (long) schematic.width() * schematic.height() * schematic.length();
    }

    private static Path worldPath(NamespacedKey key) {
        return Bukkit.getServer().getLevelDirectory().resolve("dimensions").resolve(key.getNamespace()).resolve(key.getKey());
    }

    private static String worldPrefix(UUID roundId) {
        return "arena_luckyjump_" + roundId.toString().replace("-", "") + "_";
    }

    private static void ensureNewWorld(NamespacedKey key) {
        if (Bukkit.getWorld(key) != null || Files.exists(worldPath(key), LinkOption.NOFOLLOW_LINKS)) {
            throw new IllegalStateException("LuckyJump world already exists: " + key);
        }
    }

    public static Location location(World world, Point point) {return new Location(world, point.x() + 0.5, point.y(), point.z() + 0.5);}

    private Point translated(UUID player, Point point) {
        return new Point(Math.addExact(point.x(), Objects.requireNonNull(laneOffsets.get(player), "Unknown lane")), point.y(), point.z());
    }

    public Point lanePoint(UUID player, Point point) {return translated(player, point);}

    static Point courseLuckyBlock(CoursePlan course, Point point, int offset) {
        var local = new Point(point.x() - offset, point.y(), point.z());
        return local.x() >= course.minimum().x() && local.x() <= course.maximum().x() && course.luckyBlocks().contains(local) ? local : null;
    }

    public BlockMutationTracker.Position coursePosition(BlockMutationTracker.Position position) {
        if (course == null) return null;
        var point = new Point(position.x(), position.y(), position.z());
        for (var lane : lanes.entrySet()) {
            if (!lane.getValue().getUID().equals(position.worldId())) continue;
            var local = courseLuckyBlock(course, point, laneOffsets.get(lane.getKey()));
            if (local != null) return new BlockMutationTracker.Position(COURSE_COORDINATES, local.x(), local.y(), local.z());
        }
        return null;
    }

    public boolean crossesLane(Player target, Location origin) {
        UUID id = target.getUniqueId();
        if (origin == null || course == null || !Objects.equals(lanes.get(id), origin.getWorld()) || !laneOffsets.containsKey(id)) return false;
        int offset = laneOffsets.get(id);
        return origin.getX() < course.minimum().x() + offset - 2 || origin.getX() >= course.maximum().x() + offset + 3;
    }

    record LaneWall(int x, int minY, int maxY, int minZ, int maxZ) {
        int size() {return Math.multiplyExact(maxY - minY, maxZ - minZ + 1);}
        Point blockAt(int index) {return new Point(x, minY + index % (maxY - minY), minZ + index / (maxY - minY));}
    }

    static LaneWall laneWall(CoursePlan course, int leftOffset, int rightOffset, int minY, int maxY) {
        int left = course.maximum().x() + leftOffset;
        int right = course.minimum().x() + rightOffset;
        return new LaneWall(left + (right - left) / 2, minY, maxY,
                course.minimum().z() - WALL_MARGIN, course.maximum().z() + WALL_MARGIN);
    }

    private void queueLaneWalls(IncrementalBuilder target) {
        UUID previous = null;
        for (var lane : lanes.entrySet()) {
            World world = lane.getValue();
            if (previous != null && world.equals(lanes.get(previous))) {
                var wall = laneWall(course, laneOffsets.get(previous), laneOffsets.get(lane.getKey()), world.getMinHeight(), world.getMaxHeight());
                target.add(new java.util.function.BooleanSupplier() {
                    private int cursor;
                    @Override public boolean getAsBoolean() {
                        var point = wall.blockAt(cursor++);
                        if (point.y() == wall.minY()) pin(world, point.x(), point.z());
                        var block = world.getBlockAt(point.x(), point.y(), point.z());
                        if (block.getType() != Material.BARRIER) block.setType(Material.BARRIER, false);
                        return cursor == wall.size();
                    }
                });
            }
            previous = lane.getKey();
        }
    }

    public void prepare(
            UUID roundId, CoursePlan course, List<UUID> participants, ArenaDefinition arena,
            Runnable onReady, Consumer<RuntimeException> onFailure
    ) {
        Objects.requireNonNull(roundId);
        Objects.requireNonNull(participants);
        Objects.requireNonNull(onReady);
        Objects.requireNonNull(onFailure);
        if (!owned.isEmpty()) throw new IllegalStateException("Previous LuckyJump worlds have not been cleaned up");
        if (new HashSet<>(participants).size() != participants.size() || participants.contains(null)) throw new IllegalArgumentException(
                "Duplicate or missing participant");
        validate(course, participants.size(), arena);
        this.course = course;
        this.arena = arena;
        ready = false;
        long operation = ++generation;
        try {
            String prefix = worldPrefix(roundId);
            ensureNewWorld(new NamespacedKey("katzegames", prefix + "race"));
            ensureNewWorld(new NamespacedKey("katzegames", prefix + "combat"));
            World raceWorld = create(prefix + "race");
            try {Files.createFile(raceWorld.getWorldFolder().toPath().resolve("luckyjump-lane-gap-25"));} catch (IOException exception) {
                throw new IllegalStateException(
                        "Could not save LuckyJump lane layout",
                        exception
                );
            }
            for (int i = 0; i < participants.size(); i++) {
                UUID player = participants.get(i);
                lanes.put(player, raceWorld);
                laneOffsets.put(player, laneOffset(course, i));
                for (CoursePlan.Placement placement : course.placements())
                    builds.add(new Build(
                            raceWorld,
                            placement.module().schematic(),
                            translated(player, placement.offset())
                    ));
            }
            arenaWorld = create(prefix + "combat");
            builds.add(new Build(arenaWorld, arena.schematic(), arena.origin()));
            builder = new IncrementalBuilder(
                    BLOCKS_PER_TICK, () -> {
                if (operation != generation) return;
                if (task != null) task.cancel();
                task = null;
                ready = true;
                onReady.run();
            }, exception -> {
                if (operation != generation) return;
                failPreparation(exception, onFailure);
            }
            );
            for (Build build : builds)
                builder.add(() -> {
                    build.step();
                    return build.done();
                });
            queueLaneWalls(builder);
            task = Bukkit.getScheduler().runTaskTimer(
                    KatzeGames.get(), () -> {
                        if (operation == generation) builder.tick();
                    }, 1, 1
            );
        } catch (RuntimeException exception) {
            failPreparation(exception, onFailure);
        }
    }

    private void failPreparation(RuntimeException failure, Consumer<RuntimeException> onFailure) {
        try {cleanup();} catch (RuntimeException cleanupFailure) {failure.addSuppressed(cleanupFailure);}
        onFailure.accept(failure);
    }

    public void resumePreparation(
            UUID roundId, CoursePlan course, List<UUID> participants, ArenaDefinition arena,
            Runnable onReady, Consumer<RuntimeException> onFailure
    ) {
        Objects.requireNonNull(roundId);
        Objects.requireNonNull(participants);
        Objects.requireNonNull(onReady);
        Objects.requireNonNull(onFailure);
        if (!owned.isEmpty()) throw new IllegalStateException("Previous LuckyJump worlds have not been cleaned up");
        if (participants.contains(null) || new HashSet<>(participants).size() != participants.size()) throw new IllegalArgumentException(
                "Duplicate or missing participant");
        validate(course, participants.size(), arena);
        String prefix = worldPrefix(roundId);
        List<NamespacedKey> expected = new ArrayList<>();
        NamespacedKey sharedKey = new NamespacedKey("katzegames", prefix + "race");
        NamespacedKey legacyKey = new NamespacedKey("katzegames", prefix + "0");
        boolean legacy = Bukkit.getWorld(sharedKey) == null && !Files.exists(worldPath(sharedKey), LinkOption.NOFOLLOW_LINKS)
                && (Bukkit.getWorld(legacyKey) != null || Files.exists(worldPath(legacyKey), LinkOption.NOFOLLOW_LINKS));
        if (legacy) for (int lane = 0; lane < participants.size(); lane++) expected.add(new NamespacedKey("katzegames", prefix + lane));
        else expected.add(sharedKey);
        expected.add(new NamespacedKey("katzegames", prefix + "combat"));
        try {
            for (NamespacedKey key : expected) {
                GameWorldDirectory directory = new GameWorldDirectory(Bukkit.getServer(), key);
                Path path = worldPath(key);
                World existing = Bukkit.getWorld(key);
                if (existing != null) {
                    directory.validateWorldPath(existing.getWorldFolder().toPath());
                    if (!existing.getPlayers().isEmpty()) throw new IOException("Cannot rebuild occupied LuckyJump world: " + key);
                }
                if (Files.exists(path, LinkOption.NOFOLLOW_LINKS) && !Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) throw new IOException(
                        "Invalid LuckyJump world directory: " + key);
            }
        } catch (IOException exception) {throw new IllegalStateException("Could not validate preparing LuckyJump worlds", exception);}
        this.course = course;
        this.arena = arena;
        ready = false;
        long operation = ++generation;
        try {
            for (int i = 0; i < expected.size(); i++) {
                NamespacedKey key = expected.get(i);
                World world = Bukkit.getWorld(key);
                if (world == null) world = Objects.requireNonNull(
                        WorldCreator.ofKey(key).generator(new VoidGenerator()).generateStructures(false).createWorld(),
                        "Could not resume LuckyJump world"
                );
                new GameWorldDirectory(Bukkit.getServer(), key).validateWorldPath(world.getWorldFolder().toPath());
                owned.add(key);
                world.setDifficulty(Difficulty.NORMAL);
                world.setGameRule(GameRules.SPAWN_MOBS, false);
                world.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
                world.setGameRule(GameRules.ADVANCE_TIME, false);
                world.setGameRule(GameRules.ADVANCE_WEATHER, false);
                if (legacy && i < participants.size()) {
                    UUID player = participants.get(i);
                    lanes.put(player, world);
                    laneOffsets.put(player, 0);
                    for (CoursePlan.Placement placement : course.placements()) builds.add(new Build(world, placement.module().schematic(), placement.offset()));
                } else if (!legacy && i == 0) {
                    for (int lane = 0; lane < participants.size(); lane++) {
                        UUID player = participants.get(lane);
                        lanes.put(player, world);
                        laneOffsets.put(player, restoredLaneOffset(course, lane, world.getWorldFolder().toPath()));
                        for (CoursePlan.Placement placement : course.placements())
                            builds.add(new Build(
                                    world,
                                    placement.module().schematic(),
                                    translated(player, placement.offset())
                            ));
                    }
                } else {
                    arenaWorld = world;
                    builds.add(new Build(world, arena.schematic(), arena.origin()));
                }
            }
            builder = new IncrementalBuilder(
                    BLOCKS_PER_TICK, () -> {
                if (operation != generation) return;
                if (task != null) task.cancel();
                task = null;
                ready = true;
                onReady.run();
            }, exception -> {
                if (operation != generation) return;
                cancel();
                onFailure.accept(exception);
            }
            );
            for (Build build : builds)
                builder.add(() -> {
                    build.step();
                    return build.done();
                });
            queueLaneWalls(builder);
            task = Bukkit.getScheduler().runTaskTimer(KatzeGames.get(), () -> {if (operation == generation) builder.tick();}, 1, 1);
        } catch (IOException | RuntimeException exception) {
            cancel();
            throw new IllegalStateException("Could not resume LuckyJump world preparation; saved worlds were preserved", exception);
        }
    }

    public void restore(UUID roundId, CoursePlan course, List<UUID> participants, ArenaDefinition arena, boolean racing) {
        Objects.requireNonNull(roundId);
        Objects.requireNonNull(participants);
        if (!owned.isEmpty()) throw new IllegalStateException("Previous LuckyJump worlds have not been cleaned up");
        if (participants.contains(null) || new HashSet<>(participants).size() != participants.size()) throw new IllegalArgumentException(
                "Duplicate or missing participant");
        validate(course, participants.size(), arena);
        String prefix = worldPrefix(roundId);
        List<NamespacedKey> expected = new ArrayList<>();
        NamespacedKey sharedKey = new NamespacedKey("katzegames", prefix + "race");
        NamespacedKey legacyKey = new NamespacedKey("katzegames", prefix + "0");
        boolean legacy = Bukkit.getWorld(sharedKey) == null && !Files.exists(worldPath(sharedKey), LinkOption.NOFOLLOW_LINKS)
                && (Bukkit.getWorld(legacyKey) != null || Files.exists(worldPath(legacyKey), LinkOption.NOFOLLOW_LINKS));
        if (legacy) for (int lane = 0; lane < participants.size(); lane++) expected.add(new NamespacedKey("katzegames", prefix + lane));
        else expected.add(sharedKey);
        expected.add(new NamespacedKey("katzegames", prefix + "combat"));
        try {
            for (NamespacedKey key : expected) {
                new GameWorldDirectory(Bukkit.getServer(), key);
                Path path = worldPath(key);
                if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS) || !Files.isDirectory(path.resolve("region"), LinkOption.NOFOLLOW_LINKS)) throw new IOException(
                        "Missing saved LuckyJump world or region data: " + key);
            }
            this.course = course;
            this.arena = arena;
            ready = false;
            generation++;
            for (int i = 0; i < expected.size(); i++) {
                NamespacedKey key = expected.get(i);
                World world = Bukkit.getWorld(key);
                if (world == null) world = Objects.requireNonNull(
                        WorldCreator.ofKey(key).generator(new VoidGenerator()).generateStructures(false).createWorld(),
                        "Could not load saved LuckyJump world"
                );
                new GameWorldDirectory(Bukkit.getServer(), key).validateWorldPath(world.getWorldFolder().toPath());
                owned.add(key);
                if (legacy && i < participants.size()) {
                    lanes.put(participants.get(i), world);
                    laneOffsets.put(participants.get(i), 0);
                } else if (!legacy && i == 0) {
                    for (int lane = 0; lane < participants.size(); lane++) {
                        lanes.put(participants.get(lane), world);
                        laneOffsets.put(participants.get(lane), restoredLaneOffset(course, lane, world.getWorldFolder().toPath()));
                    }
                } else arenaWorld = world;
            }
            ready = true;
            if (racing && !legacy && lanes.size() > 1) restoreLaneWalls();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not reattach saved LuckyJump worlds; recovery data was preserved", exception);
        }
    }

    private void restoreLaneWalls() {
        long operation = generation;
        Runnable finished = () -> {
            if (operation == generation && task != null) task.cancel();
            task = null;
        };
        builder = new IncrementalBuilder(BLOCKS_PER_TICK, finished, failure -> {
            finished.run();
            KatzeGames.get().getLogger().warning("Could not restore LuckyJump lane barriers: " + failure.getMessage());
        });
        queueLaneWalls(builder);
        task = Bukkit.getScheduler().runTaskTimer(KatzeGames.get(), () -> {if (operation == generation) builder.tick();}, 1, 1);
    }

    private World create(String name) {
        NamespacedKey key = new NamespacedKey("katzegames", name);
        ensureNewWorld(key);
        World world = Objects.requireNonNull(
                WorldCreator.ofKey(key).generator(new VoidGenerator()).generateStructures(false).createWorld(),
                "Could not create LuckyJump world"
        );
        owned.add(key);
        world.setDifficulty(Difficulty.NORMAL);
        world.setGameRule(GameRules.SPAWN_MOBS, false);
        world.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
        world.setGameRule(GameRules.ADVANCE_TIME, false);
        world.setGameRule(GameRules.ADVANCE_WEATHER, false);
        world.setTime(6000);
        world.setStorm(false);
        world.setThundering(false);
        world.setClearWeatherDuration(Integer.MAX_VALUE);
        return world;
    }

    public Location checkpoint(UUID player, int ordinal) {
        World world = Objects.requireNonNull(lanes.get(player), "Unknown lane");
        Point point = ordinal == 0 ? course.placements().getFirst().spawn() : course.checkpoints().get(ordinal - 1);
        return location(world, translated(player, point));
    }

    public Location finish(UUID player) {return location(Objects.requireNonNull(lanes.get(player)), translated(player, course.finishes().getFirst()));}

    public World lane(UUID player) {return lanes.get(player);}

    public World arenaWorld() {return arenaWorld;}

    public ArenaDefinition arena() {return arena;}

    public List<World> worlds() {
        List<World> result = new ArrayList<>(new java.util.LinkedHashSet<>(lanes.values()));
        if (arenaWorld != null) result.add(arenaWorld);
        return List.copyOf(result);
    }

    public UUID laneOwner(World world) {
        for (Map.Entry<UUID, World> entry : lanes.entrySet()) if (entry.getValue().equals(world)) return entry.getKey();
        return null;
    }

    public Location arenaSpawn(int index) {
        ArenaDefinition.SpawnPoint spawn = arena.spawns().get(index);
        Location result = location(arenaWorld, arena.origin().add(spawn.point()));
        result.setYaw(spawn.yaw());
        result.setPitch(spawn.pitch());
        return result;
    }

    public Location lootFallback() {return location(arenaWorld, arena.origin().add(arena.fallback()));}

    public boolean withinBounds(Block block) {
        if (block.getWorld().equals(arenaWorld)) {
            Point p = arena.origin();
            return block.getX() >= p.x() && block.getX() < p.x() + arena.schematic().width()
                    && block.getY() >= p.y() && block.getY() < p.y() + arena.schematic().height()
                    && block.getZ() >= p.z() && block.getZ() < p.z() + arena.schematic().length();
        }
        if (laneOwner(block.getWorld()) == null || course == null) return false;
        Point a = course.minimum(), b = course.maximum();
        if (block.getY() < a.y() || block.getY() > b.y() || block.getZ() < a.z() || block.getZ() > b.z()) return false;
        for (int offset : laneOffsets.values()) if (block.getX() >= a.x() + offset && block.getX() <= b.x() + offset) return true;
        return false;
    }

    public boolean owns(World world) {return world != null && owned.contains(world.getKey());}

    public boolean samePlayArea(Block origin, Block target) {
        if (!origin.getWorld().equals(target.getWorld()) || !withinBounds(target)) return false;
        if (origin.getWorld().equals(arenaWorld)) return withinBounds(origin);
        Point min = course.minimum(), max = course.maximum();
        for (int offset : laneOffsets.values()) {
            int start = min.x() + offset, end = max.x() + offset;
            if (origin.getX() >= start && origin.getX() <= end && target.getX() >= start && target.getX() <= end) return true;
        }
        return false;
    }

    public boolean ready() {return ready;}

    public void prepareArenaChunks() {
        if (arenaWorld == null || arena == null) return;
        World world = arenaWorld;
        long operation = generation;
        Set<String> requested = new HashSet<>();
        for (ArenaDefinition.SpawnPoint spawn : arena.spawns()) {
            Point point = spawn.point().add(arena.origin());
            int centerX = Math.floorDiv(point.x(), 16), centerZ = Math.floorDiv(point.z(), 16);
            for (int x = centerX - 2; x <= centerX + 2; x++)
                for (int z = centerZ - 2; z <= centerZ + 2; z++) {
                    int chunkX = x, chunkZ = z;
                    String key = world.getUID() + ":" + chunkX + ":" + chunkZ;
                    if (pinned.contains(key) || !requested.add(key)) continue;
                    world.getChunkAtAsync(chunkX, chunkZ).thenAccept(chunk -> Bukkit.getScheduler().runTask(
                            KatzeGames.get(), () -> {
                                if (operation == generation && arenaWorld == world && pinned.add(key)) chunk.addPluginChunkTicket(KatzeGames.get());
                            }
                    ));
                }
        }
    }

    public void cancel() {
        generation++;
        ready = false;
        if (task != null) task.cancel();
        task = null;
        if (builder != null) builder.cancel();
        builder = null;
        builds.clear();
    }

    public void cleanup() {
        cancel();
        for (NamespacedKey key : owned) {
            World world = Bukkit.getWorld(key);
            if (world != null && !world.getPlayers().isEmpty()) throw new IllegalStateException("Cannot remove occupied LuckyJump world: " + key);
        }
        for (NamespacedKey key : List.copyOf(owned)) {
            World world = Bukkit.getWorld(key);
            if (world != null) {
                world.removePluginChunkTickets(KatzeGames.get());
            }
            GameWorldManager.deleteChallengeWorld(key);
        }
        owned.clear();
        lanes.clear();
        laneOffsets.clear();
        pinned.clear();
        states.clear();
        arenaWorld = null;
        course = null;
        arena = null;
    }

    private void pin(World world, int x, int z) {
        int chunkX = Math.floorDiv(x, 16), chunkZ = Math.floorDiv(z, 16);
        String key = world.getUID() + ":" + chunkX + ":" + chunkZ;
        if (pinned.add(key)) world.getChunkAt(chunkX, chunkZ).addPluginChunkTicket(KatzeGames.get());
    }

    private final class Build {

        private final World world;
        private final SpongeSchematic schematic;
        private final Point offset;
        private final List<SpongeSchematic.EntityPart> entities;
        private int cursor;
        private int entityCursor;

        Build(World world, SpongeSchematic schematic, Point offset) {
            this.world = world;
            this.schematic = schematic;
            this.offset = offset;
            try {entities = schematic.blockEntityParts();} catch (IOException exception) {throw new IllegalStateException("Invalid schematic block entity", exception);}
        }

        boolean done() {return cursor >= volume(schematic) && entityCursor >= entities.size();}

        void step() {
            if (cursor < volume(schematic)) {
                int index = cursor++;
                int x = index % schematic.width(), z = (index / schematic.width()) % schematic.length(), y = index / (schematic.width() * schematic.length());
                int wx = x + offset.x(), wy = y + offset.y(), wz = z + offset.z();
                pin(world, wx, wz);
                BlockData data = states.computeIfAbsent(schematic.block(x, y, z), Bukkit::createBlockData);
                world.getBlockAt(wx, wy, wz).setBlockData(data, false);
            } else {
                SpongeSchematic.EntityPart part = entities.get(entityCursor++);
                try {
                    Structure structure = Bukkit.getStructureManager().loadStructure(new ByteArrayInputStream(part.nbt()));
                    structure.place(
                            new Location(world, offset.x() + part.x(), offset.y() + part.y(), offset.z() + part.z()), false,
                            StructureRotation.NONE, Mirror.NONE, 0, 1, new Random(0)
                    );
                } catch (IOException exception) {throw new IllegalStateException("Could not place schematic block entity", exception);}
            }
        }

    }

}


