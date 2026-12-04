package gg.itzkatze.katze.luckyjump.world;

import gg.itzkatze.katze.luckyjump.course.CoursePlan;
import gg.itzkatze.katze.luckyjump.course.ModuleDefinition.Point;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LuckyJumpLaneLayoutTest {

    @Test
    void lanesAreAdjacentAndSeparatedEvenWhenCourseIsWide() {
        CoursePlan course = new CoursePlan(List.of(), List.of(), List.of(), List.of(), new Point(-7, 60, 0), new Point(23, 80, 100));
        int first = LuckyJumpWorlds.laneOffset(course, 0);
        int second = LuckyJumpWorlds.laneOffset(course, 1);
        int third = LuckyJumpWorlds.laneOffset(course, 2);
        assertEquals(0, first);
        assertEquals(25, course.minimum().x() + second - (course.maximum().x() + first) - 1);
        assertEquals(25, course.minimum().x() + third - (course.maximum().x() + second) - 1);
        assertEquals(second - first, third - second);
    }

    @Test
    void restoringWorldKeepsItsOriginalSpacing(@TempDir Path world) throws IOException {
        CoursePlan course = new CoursePlan(List.of(), List.of(), List.of(), List.of(), new Point(-7, 60, 0), new Point(23, 80, 100));
        assertEquals(39, LuckyJumpWorlds.restoredLaneOffset(course, 1, world));
        Files.createFile(world.resolve("luckyjump-lane-gap-25"));
        assertEquals(56, LuckyJumpWorlds.restoredLaneOffset(course, 1, world));
    }

    @Test
    void barriersSitInTheGapAndCoverTheFullBuildHeight() {
        var course = new CoursePlan(List.of(), List.of(), List.of(), List.of(), new Point(-7, 60, 0), new Point(23, 80, 100));
        var wall = LuckyJumpWorlds.laneWall(course, 0, LuckyJumpWorlds.laneOffset(course, 1), -64, 320);
        assertEquals(36, wall.x());
        assertEquals(new Point(36, -64, -16), wall.blockAt(0));
        assertEquals(new Point(36, 319, 116), wall.blockAt(wall.size() - 1));
    }

    @Test
    void copiesOfTheSameCourseBlockNormalizeAcrossLanes() {
        var local = new Point(4, 64, 12);
        var course = new CoursePlan(List.of(), List.of(), List.of(), List.of(local), new Point(-7, 60, 0), new Point(23, 80, 100));
        int offset = LuckyJumpWorlds.laneOffset(course, 1);
        assertEquals(local, LuckyJumpWorlds.courseLuckyBlock(course, new Point(4 + offset, 64, 12), offset));
        org.junit.jupiter.api.Assertions.assertNull(LuckyJumpWorlds.courseLuckyBlock(course, new Point(4 + offset, 64, 13), offset));
    }

}
