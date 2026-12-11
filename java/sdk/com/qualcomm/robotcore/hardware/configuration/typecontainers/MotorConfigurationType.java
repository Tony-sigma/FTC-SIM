package com.qualcomm.robotcore.hardware.configuration.typecontainers;

/** The simulator takes a motor's numbers from robot_config.json, so these setters change nothing. */
public class MotorConfigurationType implements Cloneable {
    private double ticksPerRev = 28.0, gearing = 1.0, maxRpm = 6000.0;
    @Override public MotorConfigurationType clone() { MotorConfigurationType t = new MotorConfigurationType(); t.ticksPerRev = ticksPerRev; t.gearing = gearing; t.maxRpm = maxRpm; return t; }
    public void setTicksPerRev(double ticksPerRev) { this.ticksPerRev = ticksPerRev; }
    public void setGearing(double gearing) { this.gearing = gearing; }
    public void setMaxRPM(double maxRpm) { this.maxRpm = maxRpm; }
    public double getTicksPerRev() { return ticksPerRev; }
    public double getGearing() { return gearing; }
    public double getMaxRPM() { return maxRpm; }
}
