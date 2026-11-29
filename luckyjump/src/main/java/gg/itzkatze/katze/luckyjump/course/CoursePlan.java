package gg.itzkatze.katze.luckyjump.course;

import java.util.List;

public record CoursePlan(List<Placement> placements, List<ModuleDefinition.Point> checkpoints,
                         List<ModuleDefinition.Point> finishes, List<ModuleDefinition.Point> luckyBlocks,
                         ModuleDefinition.Point minimum, ModuleDefinition.Point maximum) {

    public CoursePlan {
        placements = List.copyOf(placements);
        checkpoints = List.copyOf(checkpoints);
        finishes = List.copyOf(finishes);
        luckyBlocks = List.copyOf(luckyBlocks);
    }

    public record Placement(int occurrence, ModuleDefinition module, ModuleDefinition.Point offset) {

        public ModuleDefinition.Point entry() {return module.entry().add(offset);}

        public ModuleDefinition.Point exit() {return module.exit().add(offset);}

        public ModuleDefinition.Point spawn() {return module.spawn().add(offset);}

    }

}
