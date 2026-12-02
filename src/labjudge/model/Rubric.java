package labjudge.model;

import labjudge.exception.InvalidRubricException;

public record Rubric(int functional, int quality, int oop, int reliability) {
    public Rubric {
        if (functional < 0 || quality < 0 || oop < 0 || reliability < 0
                || (long) functional + quality + oop + reliability != 100) throw new InvalidRubricException();
    }
}
