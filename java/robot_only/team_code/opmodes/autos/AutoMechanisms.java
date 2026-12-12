package org.firstinspires.ftc.teamcode.opmodes.autos;

import static com.pedropathing.ivy.commands.Commands.instant;
import static com.pedropathing.ivy.commands.Commands.waitMs;
import static com.pedropathing.ivy.groups.Groups.sequential;

import com.pedropathing.ivy.Command;
import com.pedropathing.math.Pose;
import com.pedropathing.math.Vector2D;
import com.qualcomm.robotcore.hardware.DcMotorEx;

import org.firstinspires.ftc.robotcore.external.Telemetry;
import org.firstinspires.ftc.robotcore.external.navigation.AngleUnit;
import org.firstinspires.ftc.teamcode.Constants;
import org.firstinspires.ftc.teamcode.Intake;
import org.firstinspires.ftc.teamcode.Robot;
import org.firstinspires.ftc.teamcode.Turret;

/**
 * What an autonomous needs besides driving: aim the turret, spin the flywheel up, feed the balls, run
 * the intakes, move the kickers. It is not an OpMode. It only uses the team's own classes (Robot,
 * Turret, Intake, Constants) and changes none of them.
 *
 * An autonomous makes one of these, tells it what to do, and calls update() on every loop.
 */
public class AutoMechanisms {

    // ---------------- settings ----------------
    /** Intake / feeder power, the same as in "LUT maker". */
    static final double INTAKE_POWER = 0.9;
    /** How long the intakes push balls into a ready flywheel for one "shoot". About enough for four balls. */
    static final double SHOOT_FEED_SECONDS = 3.0;
    /** Give up on a "shoot" after this long, ready or not, so the autonomous never gets stuck. */
    static final double SHOOT_GIVE_UP_SECONDS = 7.0;
    /**
     * Feed only while the flywheel is no more than RPM_TOO_SLOW below the speed the table asks for and no
     * more than RPM_TOO_FAST above it (0.01 = 1 %). The slow side is the strict one: after each ball the
     * wheel comes back up from below, and a ball let go early falls short. In the simulator a loose
     * tolerance made the first shots miss about half the time; with these they tipped the hive every time.
     * NOT checked on the real robot: if the real flywheel's reading never settles this closely (the hub
     * reports speed in steps of about 43 rpm), loosen RPM_TOO_SLOW a little.
     */
    static final double RPM_TOO_SLOW = 0.01, RPM_TOO_FAST = 0.04;
    /**
     * How fast the turret really turns, in degrees per second. The turret servo has no sensor, so the
     * code waits this long for it to arrive before feeding. NOT MEASURED: the Speed servo's catalogue
     * figure is about 105 with the 5.2 gearing. To measure it, send the servo from 0 to 1, time it,
     * and divide 346 by the seconds.
     */
    static final double TURRET_SPEED_DEG_PER_S = 90.0;
    /** Feed only once the turret is within this many degrees of where it was sent. */
    static final double AIM_TOLERANCE_DEG = 3.0;
    // -------------------------------------------

    private final Robot robot;
    private final Telemetry telemetry;

    private Vector2D target = null;
    private boolean intakeOn = false, flywheelOn = false, aiming = false, shooting = false;
    private double lastTime = -1.0, shootAskedAt = 0.0, fedFor = 0.0;
    /** Where the turret was sent and where it has got to, in degrees of turret travel from servo position 0. */
    private double turretWanted = Double.NaN, turretReached = Double.NaN;
    private double distance = 0.0, targetRpm = 0.0;
    private int shotsAsked = 0;

    public AutoMechanisms(Robot robot, Telemetry telemetry) {
        this.robot = robot;
        this.telemetry = telemetry;
    }

    // ---------------- what an autonomous can ask for ----------------

    /** The point on the field to shoot at (one of the hive points in Constants.Field). */
    public void setTarget(Vector2D target) {
        this.target = target;
    }

    /** Keep the turret pointed at the target from now on (or stop doing so). */
    public void setAiming(boolean on) {
        aiming = on;
    }

    /** Both intake motors pulling balls in. */
    public void setIntake(boolean on) {
        intakeOn = on;
    }

    public void setKicker(Intake.KickerPos position) {
        robot.intake.setKicker(position);
    }

    /** Spin the flywheel up and point the turret at the target, so a shot is ready sooner. Do this on the way to the shooting spot. */
    public void prepareToShoot() {
        flywheelOn = true;
        aiming = true;
    }

    /** Start one "shoot": aim, get up to speed, then feed everything on board. Ask shootingDone() when to move on. */
    public void startShooting() {
        prepareToShoot();
        shooting = true;
        shootAskedAt = lastTime < 0 ? 0.0 : lastTime;
        fedFor = 0.0;
        shotsAsked++;
    }

    /** True once the balls have been fed into a ready flywheel for long enough, or it has taken too long. */
    public boolean shootingDone() {
        return !shooting || fedFor >= SHOOT_FEED_SECONDS || lastTime - shootAskedAt >= SHOOT_GIVE_UP_SECONDS;
    }

    /** Flywheel off and stop aiming. The turret stays where it is. */
    public void rest() {
        shooting = false;
        flywheelOn = false;
        aiming = false;
    }

    /** Everything off. Call it from the OpMode's stop(). */
    public void stop() {
        rest();
        intakeOn = false;
        robot.turret.setFlywheelPower(0);
        robot.intake.setPower(0);
    }

    /** One "shoot" as a command: ends when shootingDone(), then switches the shooter off. */
    public Command shoot() {
        return Command.build()
            .setStart(() -> startShooting())
            .setDone(() -> shootingDone())
            .setEnd(endCondition -> rest());
    }

    /** Run the intakes for this many milliseconds, as a command. */
    public Command intakeFor(double milliseconds) {
        return sequential(
            instant(() -> setIntake(true)),
            waitMs(milliseconds),
            instant(() -> setIntake(false))
        );
    }

    // ---------------- call this on every loop ----------------

    /** `now` = the OpMode's getRuntime(). Call it after the follower's update(). */
    public void update(double now) {
        if (lastTime < 0) {
            lastTime = now;
            if (shooting) shootAskedAt = now;
        }
        double dt = Math.max(0.001, Math.min(0.1, now - lastTime));
        lastTime = now;

        // ---- turret: aimed from the robot's position, the same way as Turret.setTurretTarget ----
        if (target != null) {
            Pose pose = robot.drivetrain.pose();
            distance = target.distance(pose.toVector2D());   // inches along the floor, robot centre to target
            if (aiming) {
                // Before the first command the turret is where Turret believes it is (straight ahead
                // when the OpMode starts), so the wait for it to arrive is measured from there.
                if (Double.isNaN(turretReached)) {
                    double from = (((robot.turret.getTurretAngle() + Constants.Turret.degreeOffset) % 360.0) + 360.0) % 360.0;
                    turretReached = Math.min(from, Constants.Turret.servoRange / Constants.Turret.turretGearRatio);
                }
                robot.turret.setTurretTarget(target);
                // The same sum as Turret.setTurretAngle, to know where the servo was sent.
                double relative = Math.toDegrees(Math.atan2(target.y() - pose.y(), target.x() - pose.x()) - pose.heading());
                double wrapped = (((relative + Constants.Turret.degreeOffset) % 360.0) + 360.0) % 360.0;
                double travel = Constants.Turret.servoRange / Constants.Turret.turretGearRatio;   // the servo stops here
                turretWanted = Math.min(wrapped, travel);
            }
        }
        // The servo follows the command at its own speed; keep track of where it has got to.
        if (!Double.isNaN(turretWanted)) {
            double step = TURRET_SPEED_DEG_PER_S * dt;
            turretReached += Math.max(-step, Math.min(step, turretWanted - turretReached));
        }
        boolean turretThere = !Double.isNaN(turretWanted) && Math.abs(turretReached - turretWanted) <= AIM_TOLERANCE_DEG;

        // ---- hood and flywheel, from the team's lookup table ----
        Turret.LookUpTable.DataPoint shot = Turret.LookUpTable.getPoint(distance);
        if (flywheelOn) {
            targetRpm = shot.rpm;
            robot.turret.setHoodFractional(shot.hoodFractional);
            robot.turret.setFlywheelRPM(targetRpm);
        } else {
            targetRpm = 0.0;
            robot.turret.setFlywheelPower(0);
        }
        double actualRpm = Math.abs(((DcMotorEx) robot.turret.motor1).getVelocity(AngleUnit.DEGREES) / 6.0);

        // ---- feeding: the intakes are also the feeders, and there is no gate ----
        boolean speedReady = flywheelOn && targetRpm > 0 && actualRpm >= targetRpm * (1.0 - RPM_TOO_SLOW) && actualRpm <= targetRpm * (1.0 + RPM_TOO_FAST);
        boolean fire = shooting && speedReady && turretThere;
        if (fire) fedFor += dt;
        robot.intake.setPower(intakeOn || fire ? INTAKE_POWER : 0.0);

        // ---- Driver Station ----
        telemetry.addData("Intake", intakeOn ? "ON" : "off");
        telemetry.addData("Flywheel", "%.0f of %.0f rpm", actualRpm, targetRpm);
        telemetry.addData("Distance to target", "%.1f in  (hood %.2f)", distance, shot.hoodFractional);
        if (Turret.LookUpTable.table.length < 2) telemetry.addData("SHOT TABLE", "still the placeholder row: put the measured rows in Turret.LookUpTable");
        if (!Double.isNaN(turretWanted)) telemetry.addData("Turret", "%.0f deg to go", Math.abs(turretReached - turretWanted));
        telemetry.addData("Shot", !shooting ? "-" : fire ? String.format("FEEDING (%.1f of %.1f s)", fedFor, SHOOT_FEED_SECONDS) : !speedReady ? "waiting for the flywheel" : "waiting for the turret");
        telemetry.addData("Shots asked for", shotsAsked);
    }
}
