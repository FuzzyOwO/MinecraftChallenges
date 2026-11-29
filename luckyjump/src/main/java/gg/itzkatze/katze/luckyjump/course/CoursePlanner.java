package gg.itzkatze.katze.luckyjump.course;

import gg.itzkatze.katze.schematic.SpongeSchematic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.random.RandomGenerator;

public final class CoursePlanner {

    private CoursePlanner() {}

    public static CoursePlan plan(CourseDefinition counts, Map<ModuleDefinition.Category, List<ModuleDefinition>> pools, RandomGenerator random) {
        Objects.requireNonNull(counts);
        Objects.requireNonNull(pools);
        Objects.requireNonNull(random);
        Map<ModuleDefinition.Category, Deque<ModuleDefinition>> bags = new EnumMap<>(ModuleDefinition.Category.class);
        List<ModuleDefinition> selected = new ArrayList<>();
        select(selected, pools, bags, ModuleDefinition.Category.START, 1, random);
        select(selected, pools, bags, ModuleDefinition.Category.EASY, counts.easy(), random);
        select(selected, pools, bags, ModuleDefinition.Category.MEDIUM, counts.medium(), random);
        select(selected, pools, bags, ModuleDefinition.Category.HARD, counts.hard(), random);
        select(selected, pools, bags, ModuleDefinition.Category.END, 1, random);
        return assemble(selected);
    }

    public static List<SavedPlacement> save(CoursePlan plan) {
        return plan.placements().stream().map(p -> new SavedPlacement(p.module().id(), p.offset(), p.module().fingerprint())).toList();
    }

    public static CoursePlan restore(CourseDefinition counts, Map<ModuleDefinition.Category, List<ModuleDefinition>> pools, List<SavedPlacement> saved) {
        Objects.requireNonNull(counts);
        Objects.requireNonNull(pools);
        Objects.requireNonNull(saved);
        
        if (saved.size() != counts.totalModules()) throw new IllegalArgumentException("Saved course length does not match counts");

        Map<String, ModuleDefinition> catalog = new HashMap<>();
        for (List<ModuleDefinition> modules : pools.values()) {
            for (ModuleDefinition module : modules) {
                if (catalog.putIfAbsent(module.id(), module) != null) throw new IllegalArgumentException("Duplicate module ID: " + module.id());
            }
        }

        List<ModuleDefinition.Category> categories = new ArrayList<>();
        categories.add(ModuleDefinition.Category.START);
        for (int i = 0; i < counts.easy(); i++) categories.add(ModuleDefinition.Category.EASY);
        for (int i = 0; i < counts.medium(); i++) categories.add(ModuleDefinition.Category.MEDIUM);
        for (int i = 0; i < counts.hard(); i++) categories.add(ModuleDefinition.Category.HARD);
        categories.add(ModuleDefinition.Category.END);

        List<ModuleDefinition> selected = new ArrayList<>();

        for (int i = 0; i < saved.size(); i++) {
            SavedPlacement occurrence = Objects.requireNonNull(saved.get(i));
            ModuleDefinition module = catalog.get(occurrence.moduleId());
            if (module == null || module.category() != categories.get(i) || !module.fingerprint().equals(occurrence.fingerprint()))
                throw new IllegalArgumentException("Missing or changed course module: " + occurrence.moduleId());
            selected.add(module);
        }
        CoursePlan result = assemble(selected);

        for (int i = 0; i < saved.size(); i++) {
            if (!result.placements().get(i).offset().equals(saved.get(i).offset())) {
                throw new IllegalArgumentException("Changed course placement: " + saved.get(i).moduleId());
            }
        }
        return result;
    }

    private static CoursePlan assemble(List<ModuleDefinition> selected) {
        List<CoursePlan.Placement> placements = new ArrayList<>();
        List<ModuleDefinition.Point> checkpoints = new ArrayList<>(), finishes = new ArrayList<>(), lucky = new ArrayList<>();
        ModuleDefinition.Point next = new ModuleDefinition.Point(0, 64, 0);
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (ModuleDefinition module : selected) {
            ModuleDefinition.Point offset = next.subtract(module.entry());
            SpongeSchematic s = module.schematic();
            int x2 = Math.addExact(offset.x(), s.width() - 1), y2 = Math.addExact(offset.y(), s.height() - 1), z2 = Math.addExact(offset.z(), s.length() - 1);
            if (offset.y() < -64 || y2 >= 320) throw new IllegalArgumentException("Course exceeds world height");
            for (CoursePlan.Placement old : placements) {
                ModuleDefinition.Point p = old.offset();
                SpongeSchematic previous = old.module().schematic();
                if (offset.x() <= p.x() + previous.width() - 1 && x2 >= p.x() && offset.y() <= p.y() + previous.height() - 1 && y2 >= p.y()
                        && offset.z() <= p.z() + previous.length() - 1 && z2 >= p.z()) throw new IllegalArgumentException("Overlapping modules");
            }
            CoursePlan.Placement placement = new CoursePlan.Placement(placements.size(), module, offset);
            placements.add(placement);
            next = placement.exit();
            minX = Math.min(minX, offset.x());
            minY = Math.min(minY, offset.y());
            minZ = Math.min(minZ, offset.z());
            maxX = Math.max(maxX, x2);
            maxY = Math.max(maxY, y2);
            maxZ = Math.max(maxZ, z2);
            for (int z = 0; z < s.length(); z++) {
                int plates = 0;
                for (int x = 0; x < s.width(); x++)
                    for (int y = 0; y < s.height(); y++) {
                        String block = s.block(x, y, z);
                        ModuleDefinition.Point point = offset.add(new ModuleDefinition.Point(x, y, z));
                        if (block.startsWith("minecraft:light_weighted_pressure_plate")) {
                            checkpoints.add(point);
                            plates++;
                        }
                        if (module.category() == ModuleDefinition.Category.END && block.startsWith("minecraft:heavy_weighted_pressure_plate")) finishes.add(point);
                        if (block.equals("minecraft:sponge")) lucky.add(point);
                    }
                if (plates > 1) throw new IllegalArgumentException("Ambiguous checkpoint station in " + module.id());
            }
        }
        if (finishes.isEmpty()) throw new IllegalArgumentException("End module has no finish plate");
        return new CoursePlan(placements, checkpoints, finishes, lucky, new ModuleDefinition.Point(minX, minY, minZ), new ModuleDefinition.Point(maxX, maxY, maxZ));
    }

    private static void select(
            List<ModuleDefinition> result, Map<ModuleDefinition.Category, List<ModuleDefinition>> pools,
            Map<ModuleDefinition.Category, Deque<ModuleDefinition>> bags, ModuleDefinition.Category category, int count, RandomGenerator random
    ) {
        for (int i = 0; i < count; i++) {
            Deque<ModuleDefinition> bag = bags.computeIfAbsent(category, ignored -> new ArrayDeque<>());
            if (bag.isEmpty()) {
                List<ModuleDefinition> source = pools.get(category);
                if (source == null || source.isEmpty()) throw new IllegalArgumentException("Missing module category " + category);
                List<ModuleDefinition> shuffled = new ArrayList<>(source);
                for (ModuleDefinition module : shuffled) if (module.category() != category) throw new IllegalArgumentException("Wrong module category " + module.id());
                for (int j = shuffled.size() - 1; j > 0; j--) Collections.swap(shuffled, j, random.nextInt(j + 1));
                bag.addAll(shuffled);
            }
            result.add(bag.removeFirst());
        }
    }

    public record SavedPlacement(String moduleId, ModuleDefinition.Point offset, String fingerprint) {}

}
