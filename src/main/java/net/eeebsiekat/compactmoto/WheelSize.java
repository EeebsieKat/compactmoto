package net.eeebsiekat.compactmoto;

public enum WheelSize {
    SMALL(6f / 16f),
    MEDIUM(8f / 16f),
    LARGE(12f / 16f);

    private final float radius;

    WheelSize(float radius) {
        this.radius = radius;
    }

    /** Visual/physical radius in blocks. */
    public float radius() {
        return radius;
    }

    /** Radius in model pixels (16 px = 1 block). */
    public float pixelRadius() {
        return radius * 16f;
    }
}