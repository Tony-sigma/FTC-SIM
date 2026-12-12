package org.firstinspires.ftc.teamcode;

import static org.firstinspires.ftc.teamcode.BiobuzzTeleOp.*;

import android.util.Size;
import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.qualcomm.robotcore.hardware.DcMotorSimple;
import com.qualcomm.robotcore.hardware.HardwareMap;
import com.qualcomm.robotcore.hardware.Servo;
import org.firstinspires.ftc.robotcore.external.Telemetry;
import org.firstinspires.ftc.robotcore.external.hardware.camera.WebcamName;
import org.firstinspires.ftc.vision.VisionPortal;
import org.firstinspires.ftc.vision.apriltag.AprilTagClusterDetection;
import org.firstinspires.ftc.vision.apriltag.AprilTagDetection;
import org.firstinspires.ftc.vision.apriltag.AprilTagProcessor;
import java.util.ArrayList;
import java.util.List;

/**
 * Everything on the robot except the wheels, for AUTONOMOUS programs: levers, intakes and feeders, gate,
 * flywheel, hood, turret and the camera. It is not an OpMode. An autonomous makes one of these, tells
 * it what to do ("front lever out", "intake on", "shoot"), and calls update() on every loop.
 *
 * AIMING: tell it where the robot is on every loop with setPose(...) (from Pedro Pathing's follower, or
 * the fixed starting spot if the robot does not drive). The turret is then aimed from that position, and
 * the camera only corrects it when it sees our hive. Without setPose it works as before: camera only,
 * and the fixed BLIND_... values when the camera finds nothing.
 *
 * All the robot's own numbers (motor directions, servo positions, the shot table, the turret travel...)
 * are READ FROM BiobuzzTeleOp, so there is only one place to change them. Only the few settings that
 * matter in autonomous alone are here.
 */
public class BiobuzzMechanisms {

    // ---------------- settings for autonomous only ----------------
    /** How long the feeders push balls into a ready flywheel for one "shoot". About enough for four balls. */
    static final double SHOOT_FEED_SECONDS = 3.0;
    /** A "shoot" asked for on the wrong side of the hive (the raised cell opens the other way) is dropped after this long, before any ball is fed. */
    static final double WRONG_SIDE_SECONDS = 0.8;
    /** Give up on a "shoot" after this long, ready or not, so the autonomous never gets stuck. */
    static final double SHOOT_GIVE_UP_SECONDS = 7.0;
    /** Only when setPose is NOT used: if the camera has not found our hive this long after "shoot" was asked for, shoot with the fixed values below. */
    static final double CAMERA_WAIT_SECONDS = 2.0;
    /** Shooting with NEITHER the robot's position NOR the camera: turret position, hood (0 flattest .. 1 steepest) and flywheel speed. Find them by hand in the TeleOp from where the robot will stand. */
    static final double BLIND_TURRET = TURRET_CENTER, BLIND_HOOD = 1.0, BLIND_RPM = 1400.0;
    // ---------------------------------------------------------------

    private final Telemetry telemetry;
    private final DcMotorEx intakeA, intakeB, shooterLeft, shooterRight;
    private final Servo turretServo, hoodServo, gateServo;
    private final Servo[] leverFront, leverBack;
    private VisionPortal visionPortal;
    private AprilTagProcessor aprilTag;
    private final List<String> missing = new ArrayList<>();

    // What the autonomous has asked for.
    private boolean frontLeverOut = false, backLeverOut = false, intakeOn = false, flywheelOn = false, aimOn = false, shooting = false;

    private double turret = TURRET_CENTER, hood = BLIND_HOOD, targetRpm = BLIND_RPM;
    private double lastTime = -1.0, shootAskedAt = 0.0, fedFor = 0.0, unwindUntil = 0.0, sweepDirection = 1.0;
    private double speedSum = 0.0, speedSeenAt = 0.0;
    private boolean speedBlind = false, sawCellThisShot = false;
    private double lastFrameAt = 0.0;
    private boolean seesCell = false;
    private double cellBearing = 0.0, cellDistance = 0.0, cellSeenAt = -10.0;
    private int shotsAsked = 0;
    private double wrongSideFor = 0.0;
    // Aiming from the robot's position on the field (see BiobuzzTeleOp, "Aiming with the odometry").
    private boolean poseGiven = false, targetAudience;
    /** "RED" or "BLUE": whose hive this robot shoots at. */
    private final String alliance;
    private double fieldX, fieldY, fieldHeading, aimCorrection = 0.0, turretReached = TURRET_CENTER;

    /** For the alliance set in BiobuzzTeleOp (OUR_ALLIANCE). */
    public BiobuzzMechanisms(HardwareMap hardwareMap, Telemetry telemetry) {
        this(hardwareMap, telemetry, OUR_ALLIANCE);
    }

    /** For a given alliance, "RED" or "BLUE": an autonomous for the other colour than the TeleOp setting. */
    public BiobuzzMechanisms(HardwareMap hardwareMap, Telemetry telemetry, String alliance) {
        this.telemetry = telemetry;
        this.alliance = alliance;
        targetAudience = startsWithAudienceCellUp(alliance);
        intakeA = motor(hardwareMap, "intakeA", REVERSE_INTAKE_A);
        intakeB = motor(hardwareMap, "intakeB", REVERSE_INTAKE_B);
        shooterLeft = motor(hardwareMap, "shooterLeft", REVERSE_SHOOTER_LEFT);
        shooterRight = motor(hardwareMap, "shooterRight", REVERSE_SHOOTER_RIGHT);
        for (DcMotorEx m : new DcMotorEx[]{shooterLeft, shooterRight}) {
            if (m == null) continue;
            m.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.FLOAT);
            m.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);   // update() holds the speed, not the hub
        }
        turretServo = servo(hardwareMap, "turretServo", false);
        hoodServo = servo(hardwareMap, "hoodServo", false);
        gateServo = servo(hardwareMap, "gateServo", false);
        set(gateServo, GATE_CLOSED);   // shut from INIT on, so the balls the robot starts with stay put
        leverFront = new Servo[]{servo(hardwareMap, "leverFrontLeft", REVERSE_LEVER_FRONT_LEFT), servo(hardwareMap, "leverFrontRight", REVERSE_LEVER_FRONT_RIGHT)};
        leverBack = new Servo[]{servo(hardwareMap, "leverBackLeft", REVERSE_LEVER_BACK_LEFT), servo(hardwareMap, "leverBackRight", REVERSE_LEVER_BACK_RIGHT)};

        WebcamName webcam = hardwareMap.tryGet(WebcamName.class, CAMERA_NAME);
        if (webcam == null) {
            missing.add(CAMERA_NAME);
        } else {
            AprilTagProcessor.Builder tags = new AprilTagProcessor.Builder();
            if (USE_LENS_CALIBRATION) tags.setLensIntrinsics(LENS_FX, LENS_FY, LENS_CX, LENS_CY);
            aprilTag = tags.build();
            visionPortal = new VisionPortal.Builder()
                .setCamera(webcam)
                .setCameraResolution(new Size(CAMERA_WIDTH, CAMERA_HEIGHT))
                .setStreamFormat(CAMERA_MJPEG ? VisionPortal.StreamFormat.MJPEG : VisionPortal.StreamFormat.YUY2)
                .addProcessor(aprilTag)
                .build();
        }
    }

    // ---------------- what an autonomous can ask for ----------------

    public void setFrontLever(boolean out) { frontLeverOut = out; }
    public void setBackLever(boolean out) { backLeverOut = out; }
    /** Both intakes and feeders pulling balls in. The gate stays shut, so they wait at the neck. */
    public void setIntake(boolean on) { intakeOn = on; }

    /**
     * Where the robot is on the field right now: inches and RADIANS, in the Pedro Pathing coordinates
     * (see START_X_IN in BiobuzzTeleOp). Call it on every loop, before update(). With Pedro Pathing:
     *     robot.setPose(follower.pose().x(), follower.pose().y(), follower.pose().heading());
     * It is also remembered for the TeleOp that runs after the autonomous, so that carries on from here.
     */
    public void setPose(double xIn, double yIn, double headingRadians) {
        poseGiven = AIM_WITH_ODOMETRY;
        fieldX = xIn;
        fieldY = yIn;
        fieldHeading = Math.toDegrees(headingRadians);
        rememberForTeleOp();
    }

    /**
     * Which of our hive's two cells to aim at: true = the one on the audience side, false = the far one.
     * At the start of a match it is the raised one (audience side for red, far side for blue). The hive
     * tips over when enough has gone in, and then the OTHER cell is the one to shoot at. The camera
     * notices that by itself when it sees the hive; this is for when it does not.
     */
    public void setTargetCell(boolean audienceSide) {
        if (audienceSide != targetAudience) aimCorrection = 0.0;
        targetAudience = audienceSide;
        rememberForTeleOp();
    }

    private void rememberForTeleOp() {
        if (!poseGiven) return;
        poseFromAuto = new double[]{fieldX, fieldY, fieldHeading, targetAudience ? 1.0 : 0.0};
        poseFromAutoAtMs = System.currentTimeMillis();
    }

    /** Spin the flywheel up and start looking for our hive, so a shot is ready sooner. Do this on the way to the shooting spot. */
    public void prepareToShoot() {
        flywheelOn = true;
        if (!aimOn) sweepDirection = turret > TURRET_CENTER ? -1.0 : 1.0;
        aimOn = true;
    }

    /** Start one "shoot": aim, get up to speed, then feed everything on board. Ask shootingDone() when to move on. */
    public void startShooting() {
        prepareToShoot();
        shooting = true;
        shootAskedAt = lastTime < 0 ? 0.0 : lastTime;
        fedFor = 0.0;
        wrongSideFor = 0.0;
        sawCellThisShot = false;
        shotsAsked++;
    }

    /**
     * True once the feeders have pushed balls into a ready flywheel for long enough, or it has taken too
     * long, or the shot is impossible from here (the robot is on the wrong side of the hive for the cell
     * that is up: the balls stay on board for a later shot).
     */
    public boolean shootingDone() {
        return !shooting || fedFor >= SHOOT_FEED_SECONDS || lastTime - shootAskedAt >= SHOOT_GIVE_UP_SECONDS || wrongSideFor >= WRONG_SIDE_SECONDS;
    }

    /** True while the robot is on the wrong side of the hive for the cell it is aiming at: that cell opens away from it. */
    public boolean onWrongSide() {
        return poseGiven && (targetAudience ? fieldY > cellPosition(alliance, true)[1] : fieldY < cellPosition(alliance, false)[1]);
    }

    public void stopShooting() { shooting = false; }

    /** Flywheel off, stop aiming, turret back to straight ahead. */
    public void rest() {
        shooting = false;
        flywheelOn = false;
        aimOn = false;
        turret = TURRET_CENTER;
    }

    public void close() {
        power(shooterLeft, 0.0);
        power(shooterRight, 0.0);
        power(intakeA, 0.0);
        power(intakeB, 0.0);
        if (visionPortal != null) visionPortal.close();
    }

    // ---------------- call this on every loop ----------------

    /** `now` = the OpMode's getRuntime(). */
    public void update(double now) {
        if (lastTime < 0) { lastTime = now; if (shooting) shootAskedAt = now; }
        double dt = Math.max(0.001, Math.min(0.1, now - lastTime));
        lastTime = now;

        // ---- camera: our raised hive cell (see BiobuzzTeleOp for the explanation) ----
        boolean freshFrame = false;
        if (aprilTag != null) {
            List<AprilTagDetection> fresh = aprilTag.getFreshDetections();
            if (fresh != null) {
                freshFrame = true;
                seesCell = false;
                for (AprilTagDetection d : fresh) {
                    if (seesCell || !(d instanceof AprilTagClusterDetection)) continue;
                    AprilTagClusterDetection cluster = (AprilTagClusterDetection) d;
                    if (cluster.metadata == null || cluster.ftcPose == null) continue;
                    if (!cluster.metadata.name.startsWith(alliance)) continue;
                    // A cell seen upside down is the lowered one, so the raised one is the other: aim at that.
                    // Edge-on (seen from beside the hive) the camera cannot tell: such a sighting is ignored.
                    double tilt = Math.abs(cluster.ftcPose.roll);
                    if (tilt > 90.0 - ROLL_UNSURE_DEG && tilt < 90.0 + ROLL_UNSURE_DEG) continue;
                    boolean lowered = tilt >= 90;
                    boolean raisedIsAudience = cluster.metadata.name.contains("AUDIENCE") != lowered;
                    if (raisedIsAudience != targetAudience) setTargetCell(raisedIsAudience);
                    if (lowered) continue;
                    seesCell = true;
                    cellSeenAt = now;
                    cellBearing = cluster.ftcPose.bearing;
                    cellDistance = Math.sqrt(cluster.ftcPose.x * cluster.ftcPose.x + cluster.ftcPose.y * cluster.ftcPose.y + cluster.ftcPose.z * cluster.ftcPose.z);
                }
            }
        }
        boolean cellKnown = seesCell && now - cellSeenAt < 0.5;
        if (cellKnown && shooting) sawCellThisShot = true;
        // Neither the robot's position nor (in time) the camera: shoot with the fixed values instead.
        boolean blind = !poseGiven && (aprilTag == null || (shooting && !sawCellThisShot && now - shootAskedAt > CAMERA_WAIT_SECONDS));
        // What the odometry says about the shot: {turret angle left of straight ahead, distance camera to cell}.
        double[] odoAim = aimFromPose(alliance, fieldX, fieldY, fieldHeading, targetAudience);

        // ---- turret ----
        double maxStep = TURRET_SPEED_DEG_PER_S / TURRET_TRAVEL_DEG * dt;
        boolean odometryAim = false, noWayRound = false;
        if (blind && shooting) {
            turret = BLIND_TURRET;
        } else if (aimOn) {
            if (cellKnown) {
                if (freshFrame) {
                    // No further than the servo can really turn in the time since the last camera picture.
                    double limit = TURRET_SPEED_DEG_PER_S / TURRET_TRAVEL_DEG * Math.min(0.2, now - lastFrameAt) * 1.5;
                    // The camera rides on the turret, so the bearing is measured from where the turret really
                    // IS (turretReached), which is not where it was last sent while it is still swinging.
                    double seenAt = turretReached + TURRET_LEFT_SIGN * cellBearing / TURRET_TRAVEL_DEG;
                    double step = (seenAt - turret) * AIM_GAIN;
                    turret += Math.max(-limit, Math.min(limit, step));
                    // The camera shows how far out the odometry's aim is; remember it.
                    if (poseGiven && Math.abs(cellBearing) <= 2.0 * AIM_TOLERANCE_DEG && Math.abs(turretReached - turret) * TURRET_TRAVEL_DEG < 2.0) {
                        double seenAngle = (turret - TURRET_CENTER) / TURRET_LEFT_SIGN * TURRET_TRAVEL_DEG + cellBearing;
                        double angleOff = clamp(wrapDegrees(seenAngle - odoAim[0]), MAX_AIM_CORRECTION_DEG);
                        aimCorrection += 0.15 * (angleOff - aimCorrection);
                    }
                }
            } else if (poseGiven) {
                // No cell in view (or no camera): point the turret where the odometry says the cell is.
                odometryAim = true;
                double wanted = turretPositionFor(odoAim[0] + aimCorrection, turret);
                noWayRound = Double.isNaN(wanted);
                if (!noWayRound) turret = wanted;
            } else if (now >= unwindUntil) {
                turret += sweepDirection * maxStep * 0.6;
                if (turret >= TURRET_MAX) sweepDirection = -1.0;
                if (turret <= TURRET_MIN) sweepDirection = 1.0;
            }
            double fullTurn = 360.0 / TURRET_TRAVEL_DEG;
            if (cellKnown && Math.abs(cellBearing) > AIM_TOLERANCE_DEG && fullTurn < TURRET_MAX - TURRET_MIN) {
                boolean wantsMore = TURRET_LEFT_SIGN * cellBearing > 0;
                if (turret >= TURRET_MAX && turretReached >= TURRET_MAX - 0.01 && wantsMore) { turret -= fullTurn; unwindUntil = now + 360.0 / TURRET_SPEED_DEG_PER_S; }
                else if (turret <= TURRET_MIN && turretReached <= TURRET_MIN + 0.01 && !wantsMore) { turret += fullTurn; unwindUntil = now + 360.0 / TURRET_SPEED_DEG_PER_S; }
            }
        }
        turret = Math.max(TURRET_MIN, Math.min(TURRET_MAX, turret));
        set(turretServo, turret);
        if (freshFrame) lastFrameAt = now;
        // The servo follows the command at its own speed; keep track of where it has got to.
        turretReached += Math.max(-maxStep, Math.min(maxStep, turret - turretReached));
        boolean turretThere = Math.abs(turretReached - turret) * TURRET_TRAVEL_DEG <= AIM_TOLERANCE_DEG;

        // ---- hood and flywheel speed ----
        // The odometry's distance whenever the position is known (the camera only corrects the angle).
        double shotDistance = poseGiven ? odoAim[1] : cellDistance;
        if (blind && shooting) {
            hood = BLIND_HOOD;
            targetRpm = BLIND_RPM;
        } else if (cellKnown || odometryAim) {
            double[] shot = lookUpShot(shotDistance);
            hood = shot[0];
            targetRpm = shot[1];
        }
        set(hoodServo, HOOD_FLAT + hood * (HOOD_STEEP - HOOD_FLAT));

        DcMotorEx speedMotor = SHOOTER_SPEED_FROM_LEFT ? shooterLeft : shooterRight;
        double actualRpm = speedMotor == null ? 0.0 : Math.abs(speedMotor.getVelocity()) / SHOOTER_TICKS_PER_REV * 60.0;
        double shooterPower = flywheelPower(flywheelOn ? targetRpm : 0.0, actualRpm, now, dt);
        power(shooterLeft, shooterPower);
        power(shooterRight, shooterPower);

        // ---- feeders and gate ----
        boolean speedReady = flywheelOn && (!SHOOTER_HOLD_SPEED || speedBlind || atSpeed(actualRpm, targetRpm));
        boolean aimReady = blind || (cellKnown ? Math.abs(cellBearing) <= AIM_TOLERANCE_DEG : odometryAim && !noWayRound && turretThere);
        // On the wrong side of the hive nothing can go in: hold the balls (and say so to shootingDone()).
        boolean wrongSide = onWrongSide();
        wrongSideFor = shooting && wrongSide && fedFor == 0.0 ? wrongSideFor + dt : 0.0;
        boolean fire = shooting && speedReady && aimReady && !wrongSide;
        if (fire) fedFor += dt;
        double feed = (intakeOn || fire || (shooting && gateServo != null)) ? 1.0 : 0.0;
        set(gateServo, fire ? GATE_OPEN : GATE_CLOSED);   // the gate first, then the feeders
        power(intakeA, feed);
        power(intakeB, feed);

        // ---- levers ----
        for (Servo s : leverFront) set(s, frontLeverOut ? LEVER_FRONT_OUT : LEVER_FRONT_IN);
        for (Servo s : leverBack) set(s, backLeverOut ? LEVER_BACK_OUT : LEVER_BACK_IN);

        // ---- Driver Station ----
        telemetry.addData("Levers", "front %s   back %s", frontLeverOut ? "OUT" : "in", backLeverOut ? "OUT" : "in");
        telemetry.addData("Intake", intakeOn ? "ON" : "off");
        telemetry.addData("Flywheel", "%.0f of %.0f rpm", actualRpm, flywheelOn ? targetRpm : 0.0);
        if (poseGiven) {
            telemetry.addData("Aim", "%s, at the %s cell, %.1f in away", cellKnown ? "by the camera" : "by the odometry", targetAudience ? "AUDIENCE" : "SCORING", shotDistance);
            if (noWayRound) telemetry.addData("TURRET CANNOT REACH", "the hive from this heading");
            if (wrongSide) telemetry.addData("WRONG SIDE", "of the hive for this cell: not shooting");
        }
        if (aprilTag == null) telemetry.addData("Camera", poseGiven ? "none: aiming by the odometry" : "none: shooting with the fixed values");
        else if (cellKnown) telemetry.addData("Camera", "our cell: bearing %.1f  distance %.1f in", cellBearing, cellDistance);
        else telemetry.addData("Camera", blind && shooting ? "hive not found: shooting with the fixed values" : "no scorable cell in view");
        telemetry.addData("Shot", !shooting ? "-" : fire ? String.format("FIRING (%.1f of %.1f s)", fedFor, SHOOT_FEED_SECONDS) : !speedReady ? "waiting for the flywheel" : "waiting for the aim");
        telemetry.addData("Shots asked for", shotsAsked);
        if (!missing.isEmpty()) telemetry.addData("NOT in this configuration", missing);
    }

    /** The same speed control as the TeleOp: one encoder measures, both shooter motors get the same power. */
    private double flywheelPower(double wantedRpm, double measuredRpm, double now, double dt) {
        if (wantedRpm <= 0.0) {
            speedSum = 0.0;
            speedBlind = false;
            speedSeenAt = now;
            return 0.0;
        }
        double base = Math.min(1.0, wantedRpm / SHOOTER_MAX_RPM);
        if (measuredRpm > 0.1 * wantedRpm) speedSeenAt = now;
        if (now - speedSeenAt > 0.7) speedBlind = true;
        if (!SHOOTER_HOLD_SPEED || speedBlind) return base;
        double shortfall = (wantedRpm - measuredRpm) / SHOOTER_MAX_RPM;
        if (Math.abs(shortfall) < 0.03) speedSum = Math.max(-0.15, Math.min(0.15, speedSum + shortfall * dt));
        return Math.max(0.0, Math.min(1.0, base + SHOOTER_KP * shortfall + SHOOTER_KI * speedSum));
    }

    private DcMotorEx motor(HardwareMap hardwareMap, String name, boolean reversed) {
        DcMotorEx m = hardwareMap.tryGet(DcMotorEx.class, name);
        if (m == null) missing.add(name);
        else m.setDirection(reversed ? DcMotorSimple.Direction.REVERSE : DcMotorSimple.Direction.FORWARD);
        return m;
    }

    private Servo servo(HardwareMap hardwareMap, String name, boolean reversed) {
        Servo s = hardwareMap.tryGet(Servo.class, name);
        if (s == null) missing.add(name);
        else s.setDirection(reversed ? Servo.Direction.REVERSE : Servo.Direction.FORWARD);
        return s;
    }

    private static void power(DcMotorEx m, double p) {
        if (m != null) m.setPower(p);
    }

    private static void set(Servo s, double position) {
        if (s != null) s.setPosition(Math.max(0.0, Math.min(1.0, position)));
    }
}
