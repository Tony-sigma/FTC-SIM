package org.firstinspires.ftc.robotcore.external.navigation;
/** Angles that are not wrapped into -180..180. */
public enum UnnormalizedAngleUnit {
    DEGREES, RADIANS;
    public double fromDegrees(double degrees) { return this == DEGREES ? degrees : Math.toRadians(degrees); }
    public double fromRadians(double radians) { return this == RADIANS ? radians : Math.toDegrees(radians); }
}
