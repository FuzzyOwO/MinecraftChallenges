package gg.itzkatze.katze.luckyjump.course;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CourseDefinitionTest {

    @Test
    void countsIncludeStartAndEnd() {
        assertEquals(8, new CourseDefinition(3, 2, 1).totalModules());
        assertThrows(IllegalArgumentException.class, () -> new CourseDefinition(-1, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> new CourseDefinition(0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new CourseDefinition(63, 0, 0));
    }

}
