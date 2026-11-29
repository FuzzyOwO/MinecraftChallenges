package gg.itzkatze.katze.luckyjump.course;

public record CourseDefinition(int easy, int medium, int hard) {

    public CourseDefinition {
        long intermediate = (long) easy + medium + hard;
        if (easy < 0 || medium < 0 || hard < 0 || intermediate < 1 || intermediate > 62) {
            throw new IllegalArgumentException("Course requires 1 to 62 intermediate modules with nonnegative counts");
        }
    }

    public int totalModules() {
        return easy + medium + hard + 2;
    }

}
