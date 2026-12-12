package org.firstinspires.ftc.teamcode;

import android.util.Size;
import com.qualcomm.hardware.gobilda.GoBildaPinpointDriver;
import com.qualcomm.hardware.rev.RevHubOrientationOnRobot;
import com.qualcomm.robotcore.eventloop.opmode.OpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.qualcomm.robotcore.hardware.DcMotorSimple;
import com.qualcomm.robotcore.hardware.IMU;
import com.qualcomm.robotcore.hardware.Servo;
import org.firstinspires.ftc.robotcore.external.hardware.camera.WebcamName;
import org.firstinspires.ftc.robotcore.external.navigation.AngleUnit;
import org.firstinspires.ftc.robotcore.external.navigation.DistanceUnit;
import org.firstinspires.ftc.robotcore.external.navigation.Pose2D;
import org.firstinspires.ftc.vision.VisionPortal;
import org.firstinspires.ftc.vision.apriltag.AprilTagClusterDetection;
import org.firstinspires.ftc.vision.apriltag.AprilTagDetection;
import org.firstinspires.ftc.vision.apriltag.AprilTagProcessor;
import java.util.ArrayList;
import java.util.List;

/**
 * BIOBUZZ driver-controlled OpMode. Ordinary FTC code: the same file runs on the Control Hub and in
 * the simulator.
 *
 *   Left stick   drive / strafe          Right stick   turn
 *   Left trigger intake (both sides)     Right trigger shoot (waits until the flywheel and the aim are ready)
 *   Right bumper spit balls back out     Left bumper   slow mode
 *   Right stick click  AUTO-AIM on/off: the turret is kept on our hive's raised cell and the hood and the
 *                      flywheel speed are set from the distance. The ODOMETRY does the aiming (it knows
 *                      where the robot is on the field); the camera corrects it whenever it sees the cell,
 *                      and the robot still aims and shoots when the camera sees nothing or is missing.
 *   Back button        aim at our hive's OTHER cell (press it when the hive has tipped and the camera
 *                      has not noticed by itself)
 *   D-pad left/right   turret by hand (switches auto-aim off)
 *   D-pad up/down      hood by hand (only while auto-aim is off)
 *   Left stick click   NECTAR mode on/off (flywheel a little faster, for the heavier ball)
 *   A / B        front / back lever      Y  field-centric on/off     X  reset heading
 *   Second gamepad, D-pad up/down: flywheel speed for shots by hand (for building the shot table)
 *   Second gamepad, Y: "the robot is standing on its starting spot right now" (sets the position again)
 *
 * Any device that is not in the active robot configuration is simply skipped and listed on the Driver
 * Station, so this also runs on a half-built robot.
 */
@TeleOp(name = "Biobuzz TeleOp", group = "Biobuzz")
public class BiobuzzTeleOp extends OpMode {

    // =====================================================================================================
    //  ROBOT SETTINGS. Check every one of these on the real robot with the "Test: ..." OpModes first.
    // =====================================================================================================

    /** Our alliance: "RED" or "BLUE". The camera only aims at hive cells of this colour. */
    static final String OUR_ALLIANCE = "RED";

    // ---- Drive (check with "Test: Drive Motors": every wheel must roll forward on a positive power) ----
    static final boolean REVERSE_LEFT_SIDE = true;    // left motors are mounted mirrored
    static final boolean REVERSE_RIGHT_SIDE = false;
    static final double SLOW_SCALE = 0.4;

    // ---- Control Hub mounting, for the heading (check with "Test: Sensors") ----
    static final RevHubOrientationOnRobot.LogoFacingDirection HUB_LOGO = RevHubOrientationOnRobot.LogoFacingDirection.UP;
    static final RevHubOrientationOnRobot.UsbFacingDirection HUB_USB = RevHubOrientationOnRobot.UsbFacingDirection.FORWARD;

    // ---- Intakes / feeders (check with "Test: Intakes": positive must pull balls IN and up) ----
    // The two intake motors are mounted mirrored, like the shooter's, so one is reversed. The team ran the
    // feeders on the shooter program (left reversed, right not) and they worked; intakeA is taken to be
    // that "left" one. Check with "Test: Intake + Feeder": each must pull balls IN. If both push out, swap these two.
    static final boolean REVERSE_INTAKE_A = true;
    static final boolean REVERSE_INTAKE_B = false;

    // ---- Shooter (check with "Test: Shooter": both motors must turn the flywheel the SAME way) ----
    // Found on the real robot (2026-11): left reversed, right not. With both the same the two motors
    // fight; with them the other way round the flywheel spins backwards and pulls the balls back in.
    static final boolean REVERSE_SHOOTER_LEFT = true;
    static final boolean REVERSE_SHOOTER_RIGHT = false;
    /**
     * How the flywheel speed is held. The two shooter motors turn the same wheels, so the hub must NOT
     * control each one's speed by itself: the two controllers pull against each other (seen on the real
     * robot: one motor at 0 and then at 3000 rpm, the battery sagging, a grinding sound). Instead the
     * code measures the speed with ONE encoder and gives BOTH motors the same power.
     *   true  = hold the speed. Needs the encoder cable of the motor chosen in SHOOTER_SPEED_FROM_LEFT.
     *   false = plain power, no encoder needed. A stream of shots then gets weaker and weaker.
     */
    static final boolean SHOOTER_HOLD_SPEED = true;
    /** Whose encoder measures the flywheel: true = shooterLeft, false = shooterRight. Pick the one that reads steadily. */
    static final boolean SHOOTER_SPEED_FROM_LEFT = true;
    static final double SHOOTER_TICKS_PER_REV = 28.0;   // bare goBILDA Yellow Jacket motor
    /** Roughly the speed at full power. It only sets the first guess at the power; the encoder corrects the rest. */
    static final double SHOOTER_MAX_RPM = 6000.0;
    /**
     * Speed-hold tuning. Power = (speed wanted / max speed) + KP x (how far short it is, as a share of max
     * speed) + KI x (that shortfall added up over time). Raise KP if it is slow to recover after a ball;
     * lower it if the speed hunts up and down.
     */
    static final double SHOOTER_KP = 5.0, SHOOTER_KI = 2.0;
    /** Flywheel speed for shots by hand (auto-aim off). Change it live with the second gamepad's D-pad. */
    static final double MANUAL_RPM = 1400.0;
    /** A nectar needs the flywheel about this much faster than a pollen for the same shot. */
    static final double NECTAR_SPEED_FACTOR = 1.04;
    /**
     * Shoot only while the flywheel is no more than SPEED_TOO_SLOW below the speed the shot needs and no
     * more than SPEED_TOO_FAST above it (0.01 = 1 %). The slow side is the strict one: after each ball
     * the wheel comes back up from below, and a ball let go early falls short. It used to be 6 % either
     * way, and in the simulator the autonomous's first balls then tipped the hive in 2 runs of 4.
     * The price is a slightly slower burst. If the real flywheel's reading never settles this closely
     * (the hub reports speed in steps of about 43 rpm), loosen SPEED_TOO_SLOW a little.
     */
    static final double SPEED_TOO_SLOW = 0.01, SPEED_TOO_FAST = 0.04;

    // ---- Gate servo at the neck (check with "Test: Servos"). No gate on the robot? Leave it out of the configuration. ----
    static final double GATE_CLOSED = 0.0, GATE_OPEN = 1.0;

    // ---- Turret servo (check with "Test: Turret") ----
    /** Servo position that points the shooter straight ahead. */
    static final double TURRET_CENTER = 0.5;
    /** The furthest the servo may go each way before something hits or the wires wind up too far. */
    static final double TURRET_MIN = 0.0, TURRET_MAX = 1.0;
    /**
     * How many degrees the TURRET turns when the servo goes from position 0 to 1: servo travel x 15 / 70.
     * The robot has a 5-Turn servo (1800 degrees): 1800 x 15 / 70 = 385.7, a little more than one full
     * turn, so the turret can point anywhere. (A 300 degree servo would give only 64.3.) Check it with
     * "Test: Turret": moving the servo by 0.10 should turn the turret about 39 degrees.
     */
    static final double TURRET_TRAVEL_DEG = 385.7;
    /** +1 if a bigger servo position turns the turret LEFT (counter-clockwise seen from above), -1 if it turns it right. */
    static final double TURRET_LEFT_SIGN = 1.0;
    /** How fast the turret can really turn. The robot has the Speed servo: about 105 deg/s with no load, so 90 leaves a margin (a Torque servo would be about 45). NOT measured on the robot. */
    static final double TURRET_SPEED_DEG_PER_S = 90.0;
    /** Share of the aiming error corrected on each new camera frame. Lower it if the turret wobbles around the target. */
    static final double AIM_GAIN = 0.35;
    /** A cell whose roll is within this many degrees of 90 is seen edge-on: the camera's sighting of it is not used. */
    static final double ROLL_UNSURE_DEG = 30.0;
    /** Shoot only while the camera says the turret is within this many degrees of the cell. */
    static final double AIM_TOLERANCE_DEG = 3.0;

    // ---- Hood servo (check with "Test: Hood") ----
    /** Servo position with the hood at its FLATTEST shot, and at its STEEPEST shot. */
    static final double HOOD_FLAT = 0.0, HOOD_STEEP = 1.0;

    // ---- Lever servos (check with "Test: Levers") ----
    // Each lever is turned by TWO servos, one at each end of its bar. They face each other, so one of each
    // pair has to be reversed or the two fight instead of moving. CHECK EACH SERVO ALONE FIRST with
    // "Test: Levers" and the other servo of the pair unplugged from the hub.
    static final boolean REVERSE_LEVER_FRONT_LEFT = false, REVERSE_LEVER_FRONT_RIGHT = true;
    static final boolean REVERSE_LEVER_BACK_LEFT = false, REVERSE_LEVER_BACK_RIGHT = true;
    // Positions (the same number goes to both servos of a lever): folded in, and out working a flower.
    static final double LEVER_FRONT_IN = 0.0, LEVER_FRONT_OUT = 1.0;
    static final double LEVER_BACK_IN = 0.0, LEVER_BACK_OUT = 1.0;

    // ---- Odometry: goBILDA Pinpoint + two 4-Bar pods (check with "Test: Odometry", then copy its numbers here) ----
    static final String PINPOINT_NAME = "pinpoint";
    /** How far LEFT of the robot's centre the forward (X) pod is, in mm. Right of centre = negative. From the CAD. */
    static final double X_POD_OFFSET_MM = -131.0;
    /** How far FORWARD of the robot's centre the sideways (Y) pod is, in mm. Behind the centre = negative. From the CAD. */
    static final double Y_POD_OFFSET_MM = -88.8;
    static final GoBildaPinpointDriver.EncoderDirection X_POD_DIRECTION = GoBildaPinpointDriver.EncoderDirection.FORWARD;
    static final GoBildaPinpointDriver.EncoderDirection Y_POD_DIRECTION = GoBildaPinpointDriver.EncoderDirection.FORWARD;

    // ---- Aiming with the odometry ----
    /**
     * true  = the turret is aimed from the robot's position on the field (odometry), all the time. The
     *         camera only corrects it. Needs the Pinpoint, and the robot standing on its starting spot at INIT.
     * false = camera only, as before: with no cell in view the turret sweeps left and right looking for it.
     */
    static final boolean AIM_WITH_ODOMETRY = true;
    /**
     * Where the robot stands when INIT is pressed, in the SAME field coordinates as the Pedro Pathing
     * paths: inches from the field corner on the audience's left, x to the right, y away from the
     * audience. Heading 0 = facing +x, 90 = facing away from the audience. This is the start of AutoPath:
     * against the audience wall, where the middle of this 17.3 in long robot is about 10 in from it.
     * (Straight after an autonomous, the TeleOp carries on from where the autonomous ended instead.)
     */
    static final double START_X_IN = 56.0, START_Y_IN = 10.1, START_HEADING_DEG = 90.0;
    /**
     * Where the hives are, in those coordinates. These come from the simulator's model of the field,
     * NOT from a measured field: check them with a tape measure on a real one.
     * Each hive is a seesaw across the middle of the field (y = 72) with a cell at each end: the
     * AUDIENCE cell opens toward the audience, the SCORING cell toward the far wall.
     */
    static final double RED_HIVE_X_IN = 59.25, BLUE_HIVE_X_IN = 84.75, HIVE_Y_IN = 72.0;
    /** How far the RAISED cell's opening is from the middle of its hive, along y. */
    static final double CELL_FROM_HIVE_MIDDLE_IN = 13.2;
    /** How far the raised cell's opening is ABOVE the camera lens (opening 59.1 in above the floor, lens 13.8). */
    static final double CELL_ABOVE_CAMERA_IN = 45.3;
    /** The turret's turning centre, measured from the middle of the robot: inches forward, inches to the left. */
    static final double TURRET_FORWARD_IN = 0.0, TURRET_LEFT_IN = 0.0;
    /** How far the camera lens is in front of the turret's turning centre. */
    static final double CAMERA_AHEAD_OF_TURRET_IN = 6.2;
    /** The most the camera may correct the odometry's aim, in degrees. A wild camera reading cannot do more harm than this. */
    static final double MAX_AIM_CORRECTION_DEG = 20.0;

    // ---- Camera on the shooter ----
    static final String CAMERA_NAME = "Webcam 1";
    /** Picture size and format: use the ones that worked in "Test: Camera" (true = MJPEG, false = the normal YUY2). */
    static final int CAMERA_WIDTH = 640, CAMERA_HEIGHT = 480;
    static final boolean CAMERA_MJPEG = true;
    /** An Arducam needs its lens calibration (made at that picture size) for a correct distance. Fill these in and set the switch to true. */
    // These four are an ESTIMATE from the lens angle (about 100 degrees at 640x480), not a calibration:
    // better than nothing, but the distance may be well off. Correct fx and fy with the tape-measure
    // check in "Test: Camera" (TAPE_DISTANCE_IN), or replace all four with a real calibration.
    static final boolean USE_LENS_CALIBRATION = true;
    static final double LENS_FX = 380.0, LENS_FY = 380.0, LENS_CX = 320.0, LENS_CY = 240.0;

    /**
     * THE SHOT TABLE: for a distance from the camera to the cell's opening (inches: the "Target cell"
     * line on the Driver Station; without odometry, the camera's distance), how steep the hood
     * must be (0 = flattest, 1 = steepest) and how fast the flywheel must turn (rpm) for a POLLEN.
     * In between two rows the code blends them.
     *
     * These numbers come from the simulator, which guesses how much speed the wheels really give a ball.
     * They are a STARTING POINT. On the real field: auto-aim off, stand at a known distance (telemetry
     * shows it), set the hood with the D-pad and the speed with the second gamepad, and when shots go in,
     * write that row down here.
     */
    static final double[][] SHOT_TABLE = {
        // distance, hood, rpm
        {57.0, 1.00, 1355},
        {60.0, 1.00, 1370},
        {63.0, 1.00, 1393},
        {66.5, 1.00, 1426},
        {70.5, 0.93, 1456},
        {74.0, 0.86, 1490},
        {78.0, 0.79, 1523},
        {82.5, 0.79, 1557},
        {86.5, 0.72, 1591},
        {91.0, 0.72, 1627},
    };

    // =====================================================================================================

    private DcMotorEx frontLeft, frontRight, backLeft, backRight;
    private DcMotorEx intakeA, intakeB, shooterLeft, shooterRight;
    private Servo turretServo, hoodServo, gateServo;
    private Servo[] leverFront, leverBack;   // the two servos of each lever
    private IMU imu;
    private VisionPortal visionPortal;
    private AprilTagProcessor aprilTag;
    private final List<String> missing = new ArrayList<>();
    private double speedSum = 0.0, speedSeenAt = 0.0;
    private boolean speedBlind = false;
    private GoBildaPinpointDriver pinpoint;
    private double odoX, odoY, odoHeading, odoTime, speedInPerS;
    // Where INIT was pressed, and where the robot is now, in field coordinates (see START_X_IN).
    private double startX = START_X_IN, startY = START_Y_IN, startHeading = START_HEADING_DEG;
    private double fieldX = START_X_IN, fieldY = START_Y_IN, fieldHeading = START_HEADING_DEG;
    private String startFrom = "the START settings";
    /** Which of our hive's two cells is aimed at: the one on the audience side, or the far one. */
    private boolean targetAudience = startsWithAudienceCellUp();
    /** What the camera has taught the odometry aim: degrees to add to the turret angle. */
    private double aimCorrection = 0.0;
    /** Where the turret servo has really got to (it has no sensor: this follows the commands at the servo's speed). */
    private double turretReached = TURRET_CENTER;
    private boolean lastBack, lastY2;

    /** Left behind by an autonomous for the TeleOp that follows it: {x, y, heading in degrees, 1 = audience cell}, and when. */
    static double[] poseFromAuto = null;
    static long poseFromAutoAtMs = 0;

    private double turret = TURRET_CENTER, hood = 0.5, manualRpm = MANUAL_RPM;
    private boolean fieldCentric = true, autoAim = false, nectarMode = false;
    private boolean leverFrontOut = false, leverBackOut = false;
    private boolean lastA, lastB, lastY, lastRightStick, lastLeftStick, lastUp2, lastDown2;
    private double unwindUntil = 0.0;
    private double lastFrameAt = 0.0;
    private double sweepDirection = 1.0, lastLoopTime = 0.0;
    // What the camera last saw of our raised cell.
    private boolean seesCell = false;
    private double cellBearing = 0.0, cellDistance = 0.0, cellSeenAt = -10.0;
    private String cellName = "";
    private int cellPercent = 0;

    @Override
    public void init() {
        frontLeft = motor("frontLeft", REVERSE_LEFT_SIDE);
        backLeft = motor("backLeft", REVERSE_LEFT_SIDE);
        frontRight = motor("frontRight", REVERSE_RIGHT_SIDE);
        backRight = motor("backRight", REVERSE_RIGHT_SIDE);
        for (DcMotorEx m : new DcMotorEx[]{frontLeft, frontRight, backLeft, backRight}) {
            if (m != null) m.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);
        }

        intakeA = motor("intakeA", REVERSE_INTAKE_A);
        intakeB = motor("intakeB", REVERSE_INTAKE_B);
        shooterLeft = motor("shooterLeft", REVERSE_SHOOTER_LEFT);
        shooterRight = motor("shooterRight", REVERSE_SHOOTER_RIGHT);
        for (DcMotorEx m : new DcMotorEx[]{shooterLeft, shooterRight}) {
            if (m == null) continue;
            m.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.FLOAT);
            m.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);   // the code below holds the speed, not the hub
        }

        turretServo = servo("turretServo");
        hoodServo = servo("hoodServo");
        gateServo = servo("gateServo");
        leverFront = new Servo[]{leverServo("leverFrontLeft", REVERSE_LEVER_FRONT_LEFT), leverServo("leverFrontRight", REVERSE_LEVER_FRONT_RIGHT)};
        leverBack = new Servo[]{leverServo("leverBackLeft", REVERSE_LEVER_BACK_LEFT), leverServo("leverBackRight", REVERSE_LEVER_BACK_RIGHT)};

        imu = hardwareMap.tryGet(IMU.class, "imu");
        if (imu == null) {
            missing.add("imu");
        } else {
            imu.initialize(new IMU.Parameters(new RevHubOrientationOnRobot(HUB_LOGO, HUB_USB)));
            imu.resetYaw();
        }

        // Odometry. Position 0, 0 and heading 0 are where the robot stands when INIT is pressed:
        // X counts inches forward from there, Y inches to the left. Keep the robot still during INIT.
        pinpoint = hardwareMap.tryGet(GoBildaPinpointDriver.class, PINPOINT_NAME);
        if (pinpoint == null) {
            missing.add(PINPOINT_NAME);
        } else {
            pinpoint.setOffsets(X_POD_OFFSET_MM, Y_POD_OFFSET_MM, DistanceUnit.MM);
            pinpoint.setEncoderResolution(GoBildaPinpointDriver.GoBildaOdometryPods.goBILDA_4_BAR_POD);
            pinpoint.setEncoderDirections(X_POD_DIRECTION, Y_POD_DIRECTION);
            pinpoint.resetPosAndIMU();
            // Straight after an autonomous (within a minute), carry on from where it ended.
            if (poseFromAuto != null && System.currentTimeMillis() - poseFromAutoAtMs < 60000) {
                startX = poseFromAuto[0];
                startY = poseFromAuto[1];
                startHeading = poseFromAuto[2];
                targetAudience = poseFromAuto[3] > 0.5;
                startFrom = "where the autonomous ended";
            }
            poseFromAuto = null;
        }

        // The camera on the shooter, looking for the AprilTags under the hive cells.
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

        telemetry.addData("Status", "Ready. Press start.");
        if (pinpoint != null) telemetry.addData("Robot must be standing at", "x %.1f  y %.1f  facing %.0f deg (%s)", startX, startY, startHeading, startFrom);
        if (!missing.isEmpty()) telemetry.addData("NOT in this configuration", missing);
    }

    @Override
    public void loop() {
        double now = getRuntime();
        double dt = Math.max(0.001, Math.min(0.1, now - lastLoopTime));
        lastLoopTime = now;

        // ---- driving ----
        double forward = -gamepad1.left_stick_y;   // stick forward is negative
        double strafe = gamepad1.left_stick_x;
        double turn = gamepad1.right_stick_x;
        double heading = imu == null ? 0.0 : imu.getRobotYawPitchRollAngles().getYaw(AngleUnit.RADIANS);

        if (gamepad1.y && !lastY) fieldCentric = !fieldCentric;
        lastY = gamepad1.y;
        if (gamepad1.x && imu != null) imu.resetYaw();
        if (fieldCentric && imu != null) {
            // heading is counter-clockwise (left turn = positive), as the IMU reports it.
            double f = forward * Math.cos(heading) - strafe * Math.sin(heading);
            double s = forward * Math.sin(heading) + strafe * Math.cos(heading);
            forward = f;
            strafe = s;
        }
        double scale = gamepad1.left_bumper ? SLOW_SCALE : 1.0;
        double biggest = Math.max(Math.abs(forward) + Math.abs(strafe) + Math.abs(turn), 1.0);
        power(frontLeft, (forward + strafe + turn) / biggest * scale);
        power(frontRight, (forward - strafe - turn) / biggest * scale);
        power(backLeft, (forward - strafe + turn) / biggest * scale);
        power(backRight, (forward + strafe - turn) / biggest * scale);

        // ---- odometry: where the robot is and how fast it is going ----
        if (pinpoint != null) {
            pinpoint.update();   // must be called every loop, or the numbers never change
            Pose2D pose = pinpoint.getPosition();
            double x = pose.getX(DistanceUnit.INCH), y = pose.getY(DistanceUnit.INCH);
            double time = getRuntime();
            if (odoTime > 0 && time > odoTime) speedInPerS = Math.hypot(x - odoX, y - odoY) / (time - odoTime);
            odoX = x;
            odoY = y;
            odoHeading = pose.getHeading(AngleUnit.DEGREES);
            odoTime = time;
            // The Pinpoint counts from where INIT was pressed (forward, left). Turn that into field coordinates.
            if (gamepad2.y && !lastY2) {
                // "The robot is standing on its starting spot right now."
                pinpoint.setPosition(new Pose2D(DistanceUnit.INCH, 0, 0, AngleUnit.DEGREES, 0));
                startX = START_X_IN;
                startY = START_Y_IN;
                startHeading = START_HEADING_DEG;
                startFrom = "set again with the second gamepad's Y";
                odoX = 0.0;
                odoY = 0.0;
                odoHeading = 0.0;
                aimCorrection = 0.0;
            }
            double turnedBy = Math.toRadians(startHeading);
            fieldX = startX + odoX * Math.cos(turnedBy) - odoY * Math.sin(turnedBy);
            fieldY = startY + odoX * Math.sin(turnedBy) + odoY * Math.cos(turnedBy);
            fieldHeading = startHeading + odoHeading;
        }
        lastY2 = gamepad2.y;
        boolean poseKnown = AIM_WITH_ODOMETRY && pinpoint != null;
        // Back button: aim at our hive's other cell (after a tip the camera has not seen).
        if (gamepad1.back && !lastBack) { targetAudience = !targetAudience; aimCorrection = 0.0; }
        lastBack = gamepad1.back;

        // ---- camera: find our raised cell ----
        // Each hive cell has a cluster of four AprilTags, and the SDK reports a cluster as one detection
        // that points at the centre of the cell's opening. Ours has a name starting with our colour, and
        // the raised cell (the one we can score in) is the right way up: roll between -90 and 90.
        boolean freshFrame = false;
        if (aprilTag != null) {
            List<AprilTagDetection> fresh = aprilTag.getFreshDetections();   // null until the camera has a new picture
            if (fresh != null) {
                freshFrame = true;
                seesCell = false;
                for (AprilTagDetection d : fresh) {
                    if (seesCell || !(d instanceof AprilTagClusterDetection)) continue;
                    AprilTagClusterDetection cluster = (AprilTagClusterDetection) d;
                    if (cluster.metadata == null || cluster.ftcPose == null) continue;
                    if (!cluster.metadata.name.startsWith(OUR_ALLIANCE)) continue;
                    // The camera can see which of our two cells is up. A cell seen upside down (roll past
                    // 90) is the LOWERED one, so the raised one is the other: aim the odometry at that.
                    // Seen from beside the hive a cell is edge-on (roll near 90 either way) and the camera
                    // cannot tell: such a sighting is ignored.
                    double tilt = Math.abs(cluster.ftcPose.roll);
                    if (tilt > 90.0 - ROLL_UNSURE_DEG && tilt < 90.0 + ROLL_UNSURE_DEG) continue;
                    boolean lowered = tilt >= 90;
                    boolean raisedIsAudience = cluster.metadata.name.contains("AUDIENCE") != lowered;
                    if (raisedIsAudience != targetAudience) { targetAudience = raisedIsAudience; aimCorrection = 0.0; }
                    if (lowered) continue;
                    seesCell = true;
                    cellSeenAt = now;
                    cellName = cluster.metadata.name;
                    cellPercent = cluster.percentClusterFound;
                    cellBearing = cluster.ftcPose.bearing;
                    // Straight-line distance from the camera to the cell's opening.
                    cellDistance = Math.sqrt(cluster.ftcPose.x * cluster.ftcPose.x + cluster.ftcPose.y * cluster.ftcPose.y + cluster.ftcPose.z * cluster.ftcPose.z);
                }
            }
        }
        // A picture older than half a second is no use for aiming.
        boolean cellKnown = seesCell && now - cellSeenAt < 0.5;
        // What the odometry says about the shot: {turret angle left of straight ahead, distance camera to cell}.
        double[] odoAim = aimFromPose(fieldX, fieldY, fieldHeading, targetAudience);

        // ---- turret ----
        if (gamepad1.right_stick_button && !lastRightStick) {
            autoAim = !autoAim;
            sweepDirection = turret > TURRET_CENTER ? -1.0 : 1.0;   // start any search by coming back towards the middle
        }
        lastRightStick = gamepad1.right_stick_button;
        double maxStep = TURRET_SPEED_DEG_PER_S / TURRET_TRAVEL_DEG * dt;   // furthest the servo can really get in one loop
        if (gamepad1.dpad_left) { turret += TURRET_LEFT_SIGN * maxStep; autoAim = false; }
        if (gamepad1.dpad_right) { turret -= TURRET_LEFT_SIGN * maxStep; autoAim = false; }
        boolean odometryAim = false, noWayRound = false;
        if (autoAim) {
            if (cellKnown) {
                // The camera rides on the turret, so the bearing is how many degrees the turret still has
                // to turn left. Correct a share of it on every new picture, never faster than the servo.
                if (freshFrame) {
                    // No further than the servo can really turn in the time since the last camera picture.
                    double limit = TURRET_SPEED_DEG_PER_S / TURRET_TRAVEL_DEG * Math.min(0.2, now - lastFrameAt) * 1.5;
                    // The camera rides on the turret, so the bearing is measured from where the turret really
                    // IS (turretReached), which is not where it was last sent while it is still swinging.
                    double seenAt = turretReached + TURRET_LEFT_SIGN * cellBearing / TURRET_TRAVEL_DEG;
                    double step = (seenAt - turret) * AIM_GAIN;
                    turret += Math.max(-limit, Math.min(limit, step));
                    // While the camera has the cell nearly centred and the turret has settled, it shows how
                    // far out the odometry's aim is. Remember that for when the camera loses the cell.
                    if (poseKnown && Math.abs(cellBearing) <= 2.0 * AIM_TOLERANCE_DEG && Math.abs(turretReached - turret) * TURRET_TRAVEL_DEG < 2.0) {
                        double seenAngle = (turret - TURRET_CENTER) / TURRET_LEFT_SIGN * TURRET_TRAVEL_DEG + cellBearing;
                        double angleOff = clamp(wrapDegrees(seenAngle - odoAim[0]), MAX_AIM_CORRECTION_DEG);
                        aimCorrection += 0.15 * (angleOff - aimCorrection);
                    }
                }
            } else if (poseKnown) {
                // No cell in view (or no camera): point the turret where the odometry says the cell is.
                // The servo is sent straight there and gets there at its own speed.
                odometryAim = true;
                double wanted = turretPositionFor(odoAim[0] + aimCorrection, turret);
                noWayRound = Double.isNaN(wanted);
                if (!noWayRound) turret = wanted;
            } else if (now >= unwindUntil) {
                // Nothing in view: sweep slowly from one end to the other until the cell shows up.
                turret += sweepDirection * maxStep * 0.6;
                if (turret >= TURRET_MAX) sweepDirection = -1.0;
                if (turret <= TURRET_MIN) sweepDirection = 1.0;
            }
            // At the end of its travel with the cell still further round: a turret with more than a full
            // turn of travel can get there the other way, by going one whole turn back. It takes a
            // few seconds, during which the camera sees nothing.
            double fullTurn = 360.0 / TURRET_TRAVEL_DEG;
            if (cellKnown && Math.abs(cellBearing) > AIM_TOLERANCE_DEG && fullTurn < TURRET_MAX - TURRET_MIN) {
                boolean wantsMore = TURRET_LEFT_SIGN * cellBearing > 0;
                if (turret >= TURRET_MAX && turretReached >= TURRET_MAX - 0.01 && wantsMore) { turret -= fullTurn; unwindUntil = now + 360.0 / TURRET_SPEED_DEG_PER_S; }
                else if (turret <= TURRET_MIN && turretReached <= TURRET_MIN + 0.01 && !wantsMore) { turret += fullTurn; unwindUntil = now + 360.0 / TURRET_SPEED_DEG_PER_S; }
            }
        }
        turret = Math.max(TURRET_MIN, Math.min(TURRET_MAX, turret));
        boolean turretAtEnd = autoAim && cellKnown && (turret <= TURRET_MIN || turret >= TURRET_MAX) && Math.abs(cellBearing) > AIM_TOLERANCE_DEG;
        set(turretServo, turret);
        if (freshFrame) lastFrameAt = now;
        // The servo follows the command at its own speed; keep track of where it has got to.
        turretReached += Math.max(-maxStep, Math.min(maxStep, turret - turretReached));
        boolean turretThere = Math.abs(turretReached - turret) * TURRET_TRAVEL_DEG <= AIM_TOLERANCE_DEG;

        // ---- hood and flywheel speed ----
        if (gamepad1.left_stick_button && !lastLeftStick) nectarMode = !nectarMode;
        lastLeftStick = gamepad1.left_stick_button;
        if (gamepad2.dpad_up && !lastUp2) manualRpm += 25.0;
        if (gamepad2.dpad_down && !lastDown2) manualRpm -= 25.0;
        lastUp2 = gamepad2.dpad_up;
        lastDown2 = gamepad2.dpad_down;
        manualRpm = Math.max(0.0, Math.min(SHOOTER_MAX_RPM, manualRpm));

        double targetRpm = manualRpm;
        String shotNote = "by hand";
        // The distance for the shot comes from the odometry whenever the robot's position is known, so
        // it is always measured the same way (the camera only corrects the turret's angle). With no
        // odometry it is the camera's.
        double shotDistance = poseKnown ? odoAim[1] : cellDistance;
        if (autoAim && (cellKnown || odometryAim)) {
            // From the table: the two rows around this distance, blended.
            double[] shot = lookUpShot(shotDistance);
            hood = shot[0];
            targetRpm = shot[1];
            boolean wrongSide = targetAudience ? fieldY > cellPosition(true)[1] : fieldY < cellPosition(false)[1];
            shotNote = poseKnown && wrongSide ? "WRONG SIDE of the hive for this cell"
                : shotDistance < SHOT_TABLE[0][0] - 2.0 ? "TOO CLOSE - back away"
                : shotDistance > SHOT_TABLE[SHOT_TABLE.length - 1][0] + 2.0 ? "TOO FAR - drive closer" : "from the table";
        } else if (!autoAim) {
            if (gamepad1.dpad_up) hood += 0.6 * dt;
            if (gamepad1.dpad_down) hood -= 0.6 * dt;
        }
        hood = Math.max(0.0, Math.min(1.0, hood));
        set(hoodServo, HOOD_FLAT + hood * (HOOD_STEEP - HOOD_FLAT));
        if (nectarMode) targetRpm *= NECTAR_SPEED_FACTOR;

        // The flywheel's speed comes from one encoder, and both shooter motors get the same power.
        DcMotorEx speedMotor = SHOOTER_SPEED_FROM_LEFT ? shooterLeft : shooterRight;
        double actualRpm = speedMotor == null ? 0.0 : Math.abs(speedMotor.getVelocity()) / SHOOTER_TICKS_PER_REV * 60.0;
        double shooterPower = flywheelPower(targetRpm, actualRpm, now, dt);
        power(shooterLeft, shooterPower);
        power(shooterRight, shooterPower);

        // ---- intake, feeders, gate ----
        boolean shoot = gamepad1.right_trigger > 0.3;
        boolean intake = gamepad1.left_trigger > 0.3;
        boolean speedReady = !SHOOTER_HOLD_SPEED || speedBlind || atSpeed(actualRpm, targetRpm);
        // Aimed: the camera says so while it sees the cell; otherwise the turret has reached the odometry's angle.
        boolean aimReady = !autoAim || (cellKnown ? Math.abs(cellBearing) <= AIM_TOLERANCE_DEG : odometryAim && !noWayRound && turretThere);
        boolean fire = shoot && speedReady && aimReady;
        // With a gate the feeders may run while it is shut (the balls wait at the neck). Without one, the
        // feeders are the only thing holding a ball back, so they wait for the shot to be ready.
        double feed = gamepad1.right_bumper ? -1.0 : (intake || fire || (shoot && gateServo != null)) ? 1.0 : 0.0;
        power(intakeA, feed);
        power(intakeB, feed);
        set(gateServo, fire ? GATE_OPEN : GATE_CLOSED);

        // ---- levers ----
        if (gamepad1.a && !lastA) leverFrontOut = !leverFrontOut;
        if (gamepad1.b && !lastB) leverBackOut = !leverBackOut;
        lastA = gamepad1.a;
        lastB = gamepad1.b;
        setLever(leverFront, leverFrontOut ? LEVER_FRONT_OUT : LEVER_FRONT_IN);
        setLever(leverBack, leverBackOut ? LEVER_BACK_OUT : LEVER_BACK_IN);

        // ---- Driver Station ----
        telemetry.addData("Drive", fieldCentric && imu != null ? "field-centric" : "robot-centric");
        telemetry.addData("Heading", "%.1f deg", Math.toDegrees(heading));
        telemetry.addData("Auto-aim", !autoAim ? "off" : cellKnown ? "ON, by the camera" : odometryAim ? "ON, by the odometry" : "ON, searching");
        if (poseKnown) {
            telemetry.addData("Target cell", "%s side, %.1f in away  (Back button = the other cell)", targetAudience ? "AUDIENCE" : "SCORING", shotDistance);
            telemetry.addData("Camera's correction to the aim", "%.1f deg", aimCorrection);
        }
        if (noWayRound) telemetry.addData("TURRET CANNOT REACH", "turn the robot towards the hive");
        if (cellKnown) telemetry.addData("Camera", "%s  bearing %.1f  distance %.1f in  %d%% seen", cellName, cellBearing, cellDistance, cellPercent);
        else telemetry.addData("Camera", aprilTag == null ? "no camera" : "no scorable cell in view");
        telemetry.addData("Turret / hood", "%.3f / %.2f", turret, hood);
        if (turretAtEnd) telemetry.addData("TURRET AT ITS END", cellBearing > 0 ? "turn the robot LEFT" : "turn the robot RIGHT");
        telemetry.addData("Flywheel", "%.0f of %.0f rpm (%s)%s", actualRpm, targetRpm, shotNote, nectarMode ? "  NECTAR" : "");
        if (speedBlind && SHOOTER_HOLD_SPEED) telemetry.addData("FLYWHEEL", "no speed reading (jam, or encoder cable): running on plain power");
        telemetry.addData("Shot", fire ? "FIRING" : !shoot ? (speedReady && aimReady ? "ready" : "not ready") : !speedReady ? "waiting for the flywheel" : "waiting for the aim");
        if (pinpoint != null) {
            telemetry.addData("Position", "x %.1f in  y %.1f in  facing %.1f deg", odoX, odoY, odoHeading);
            telemetry.addData("On the field", "x %.1f  y %.1f  facing %.0f deg (started from %s)", fieldX, fieldY, wrapDegrees(fieldHeading), startFrom);
            telemetry.addData("Speed", "%.1f in/s  (odometry %s)", speedInPerS, pinpoint.getDeviceStatus());
        }
        if (frontLeft != null) telemetry.addData("Front left encoder", frontLeft.getCurrentPosition());
        if (!missing.isEmpty()) telemetry.addData("NOT in this configuration", missing);
    }

    @Override
    public void stop() {
        if (visionPortal != null) visionPortal.close();
    }

    /**
     * The power for BOTH shooter motors that brings the flywheel to `wantedRpm` and keeps it there.
     * If the encoder shows nothing for a moment while power is on (a jam, or its cable is out), it stops
     * trusting it and falls back to plain power, so a dead encoder can never send the motors to full speed.
     */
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
        // Only add up the shortfall once the speed is close, so spinning up from rest does not overshoot.
        if (Math.abs(shortfall) < 0.03) speedSum = Math.max(-0.15, Math.min(0.15, speedSum + shortfall * dt));
        return Math.max(0.0, Math.min(1.0, base + SHOOTER_KP * shortfall + SHOOTER_KI * speedSum));
    }

    /** True while the flywheel is close enough to the speed wanted for a ball to be let go. */
    static boolean atSpeed(double actualRpm, double wantedRpm) {
        return actualRpm >= wantedRpm * (1.0 - SPEED_TOO_SLOW) && actualRpm <= wantedRpm * (1.0 + SPEED_TOO_FAST);
    }

    /** At the start of a match one cell of each hive is up: the audience-side one for red, the far one for blue. */
    static boolean startsWithAudienceCellUp() {
        return startsWithAudienceCellUp(OUR_ALLIANCE);
    }

    /** The same for either alliance ("RED" or "BLUE"): an autonomous can be for the other colour than the TeleOp setting. */
    static boolean startsWithAudienceCellUp(String alliance) {
        return alliance.equals("RED");
    }

    /** Where the opening of one of OUR hive's cells is on the field when that cell is the raised one: {x, y}. */
    static double[] cellPosition(boolean audienceCell) {
        return cellPosition(OUR_ALLIANCE, audienceCell);
    }

    static double[] cellPosition(String alliance, boolean audienceCell) {
        double x = alliance.equals("RED") ? RED_HIVE_X_IN : BLUE_HIVE_X_IN;
        return new double[]{x, HIVE_Y_IN + (audienceCell ? -CELL_FROM_HIVE_MIDDLE_IN : CELL_FROM_HIVE_MIDDLE_IN)};
    }

    /**
     * The shot as the odometry sees it, for a robot at x, y (inches) facing headingDeg on the field:
     * {how many degrees LEFT of straight ahead the turret must point, distance from the camera to the cell's opening}.
     */
    static double[] aimFromPose(double x, double y, double headingDeg, boolean audienceCell) {
        return aimFromPose(OUR_ALLIANCE, x, y, headingDeg, audienceCell);
    }

    static double[] aimFromPose(String alliance, double x, double y, double headingDeg, boolean audienceCell) {
        double heading = Math.toRadians(headingDeg);
        // The turret's turning centre on the field.
        double turretX = x + TURRET_FORWARD_IN * Math.cos(heading) - TURRET_LEFT_IN * Math.sin(heading);
        double turretY = y + TURRET_FORWARD_IN * Math.sin(heading) + TURRET_LEFT_IN * Math.cos(heading);
        double[] cell = cellPosition(alliance, audienceCell);
        double dx = cell[0] - turretX, dy = cell[1] - turretY;
        double angle = wrapDegrees(Math.toDegrees(Math.atan2(dy, dx)) - headingDeg);
        double flat = Math.hypot(dx, dy) - CAMERA_AHEAD_OF_TURRET_IN;   // along the floor, from the lens
        return new double[]{angle, Math.hypot(flat, CELL_ABOVE_CAMERA_IN)};
    }

    /**
     * The servo position that points the turret `angleDeg` left of straight ahead. A turret with more than
     * a full turn of travel can often get there two ways: this picks the one nearest to where it is now,
     * so it does not swing all the way round for nothing. NaN when the turret cannot point there at all.
     */
    static double turretPositionFor(double angleDeg, double current) {
        double best = Double.NaN;
        for (int turns = -1; turns <= 1; turns++) {
            double position = TURRET_CENTER + TURRET_LEFT_SIGN * (wrapDegrees(angleDeg) + 360.0 * turns) / TURRET_TRAVEL_DEG;
            if (position < TURRET_MIN || position > TURRET_MAX) continue;
            if (Double.isNaN(best) || Math.abs(position - current) < Math.abs(best - current)) best = position;
        }
        return best;
    }

    /** An angle brought into -180..180 degrees. */
    static double wrapDegrees(double degrees) {
        double d = degrees % 360.0;
        return d > 180.0 ? d - 360.0 : d <= -180.0 ? d + 360.0 : d;
    }

    static double clamp(double value, double limit) {
        return Math.max(-limit, Math.min(limit, value));
    }

    /** Hood (0..1) and flywheel rpm for a distance, blended between the two nearest rows of the table. */
    static double[] lookUpShot(double distance) {
        double[][] t = SHOT_TABLE;
        if (distance <= t[0][0]) return new double[]{t[0][1], t[0][2]};
        for (int i = 1; i < t.length; i++) {
            if (distance <= t[i][0]) {
                double k = (distance - t[i - 1][0]) / (t[i][0] - t[i - 1][0]);
                return new double[]{t[i - 1][1] + k * (t[i][1] - t[i - 1][1]), t[i - 1][2] + k * (t[i][2] - t[i - 1][2])};
            }
        }
        return new double[]{t[t.length - 1][1], t[t.length - 1][2]};
    }

    /** A motor from the configuration, or null (and a note for the Driver Station) when it is not there. */
    private DcMotorEx motor(String name, boolean reversed) {
        DcMotorEx m = hardwareMap.tryGet(DcMotorEx.class, name);
        if (m == null) missing.add(name);
        else m.setDirection(reversed ? DcMotorSimple.Direction.REVERSE : DcMotorSimple.Direction.FORWARD);
        return m;
    }

    private Servo servo(String name) {
        Servo s = hardwareMap.tryGet(Servo.class, name);
        if (s == null) missing.add(name);
        return s;
    }

    /** One of a lever's two servos, or null (and a note for the Driver Station) when it is not in the configuration. */
    private Servo leverServo(String name, boolean reversed) {
        Servo s = servo(name);
        if (s != null) s.setDirection(reversed ? Servo.Direction.REVERSE : Servo.Direction.FORWARD);
        return s;
    }

    /** Send both servos of a lever to the same position. */
    private static void setLever(Servo[] pair, double position) {
        for (Servo s : pair) set(s, position);
    }

    private static void power(DcMotorEx m, double p) {
        if (m != null) m.setPower(p);
    }

    private static void set(Servo s, double position) {
        if (s != null) s.setPosition(Math.max(0.0, Math.min(1.0, position)));
    }
}
