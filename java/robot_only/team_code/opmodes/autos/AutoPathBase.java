package org.firstinspires.ftc.teamcode.opmodes.autos;

import static com.pedropathing.ivy.commands.Commands.instant;
import static com.pedropathing.ivy.commands.Commands.waitUntil;
import static com.pedropathing.ivy.groups.Groups.race;
import static com.pedropathing.ivy.groups.Groups.sequential;
import static com.pedropathing.ivy.pedro.PedroCommands.follow;

import com.pedropathing.api.Paths;
import com.pedropathing.api.PoseFactory;
import com.pedropathing.ivy.Command;
import com.pedropathing.math.Pose;
import com.pedropathing.math.Vector2D;
import com.pedropathing.paths.Path;

import org.firstinspires.ftc.teamcode.Alliance;
import org.firstinspires.ftc.teamcode.Constants;
import org.firstinspires.ftc.teamcode.Intake;

/**
 * The seven-path autonomous: everything except the points themselves. Each autonomous on the Driver
 * Station (AutoPath, AutoPath 2, and their blue versions) is a small file that gives this its ten points
 * and says which alliance it is for.
 *
 *   (start)        shoot the balls the robot starts with            <- SHOOT_PRELOAD_FIRST
 *   path 1         front kicker DOWN as it starts (it stays down until path 7); to a spot in front of
 *                  the first flower
 *   path 2         straight in to the flower
 *   end of path 2  intake for INTAKE_1_MS
 *   path 3         straight back out
 *   path 4         the curve across to the other side; flywheel spins up and the turret turns to the hive
 *   path 5         straight in to the second flower
 *   end of path 5  shoot; then intake for INTAKE_2_MS; then shoot again
 *   path 6         straight back out
 *   path 7         kickers back UP as it starts; to the loading zone
 *   last 3 seconds wherever it is by then: stop moving and shoot one last time   <- LAST_SHOT_AT_SECONDS
 *
 * The robot reaches both flowers front first, so only the front kicker is used.
 *
 * BLUE: the field is the same for both alliances turned half a turn about its middle, so a blue
 * autonomous uses the red points turned the same way: x becomes size - x, y becomes size - y (size is
 * Constants.Field.size), and the heading gets 180 degrees added. This file does that; the points are
 * always written as RED ones.
 *
 * COORDINATES: the same as the rest of this code (BaseTeleop, Constants.Field): inches measured from
 * the walls, so a robot standing against a wall has its middle half a robot away from it.
 *
 * The turret is aimed from the robot's position (Turret.setTurretTarget). The camera is not used.
 */
public abstract class AutoPathBase extends AutoOpMode {

    /**
     * The ten points of the route, written for RED, each {x, y, heading in degrees}, in this order:
     * start, path1, point2, point3, point4, point4Control1, point5, point6, point7Start, point7.
     */
    protected abstract double[][] points();

    // ---------------- settings ----------------
    /** The robot starts with four balls and cannot hold more, so they are shot before collecting. Set to false to skip that. */
    static final boolean SHOOT_PRELOAD_FIRST = true;
    /** How long to run the intakes at the first flower (end of path 2) and at the second (end of path 5), in milliseconds. */
    static final double INTAKE_1_MS = 2500, INTAKE_2_MS = 2000;
    /**
     * What the first shots (the balls it starts with) are aimed at: the cell of our hive that is raised
     * when the match starts. Constants.Field calls that one the "Audience" cell for either alliance.
     */
    private Vector2D firstTarget() {
        return blue() ? Constants.Field.blueHiveAudience : Constants.Field.redHiveAudience;
    }

    /**
     * What every later shot is aimed at: our hive's other cell. The first shots tip the hive over, so
     * that cell comes up, and all the later shots are taken from that side of the field. If the first
     * shots do NOT tip the hive, the later ones are wasted: this robot has no way to know.
     * (Constants.Field.getShootTarget gives the same answer for red. For BLUE it returns the cell on the
     * other side of the hive from the robot, so it is not used here.)
     */
    private Vector2D laterTarget() {
        return blue() ? Constants.Field.blueHiveScoring : Constants.Field.redHiveScoring;
    }

    private boolean blue() {
        return getAlliance() == Alliance.BLUE;
    }

    /**
     * When the clock (seconds since start) reaches this, the robot stops wherever it is and shoots one
     * last time. Autonomous lasts 30 seconds, so 27 leaves the last three for that.
     */
    static final double LAST_SHOT_AT_SECONDS = 27.0;
    /**
     * If the robot has moved less than STUCK_INCHES and turned less than STUCK_DEGREES for STUCK_SECONDS
     * while following a path, it is pushing against something (a flower, a wall, another robot): give the
     * path up and carry on with the next step. Without this the autonomous would wait there for ever.
     */
    static final double STUCK_SECONDS = 0.6, STUCK_INCHES = 0.4, STUCK_DEGREES = 2.0;
    // -------------------------------------------

    private final PoseFactory poseFactory = PoseFactory.degrees();

    private Pose start, path1, point2, point3, point4, point4Control1, point5, point6, point7Start, point7;

    /** One point of the route as a Pedro Pathing pose, turned half a turn for blue. */
    private Pose pose(double[] p) {
        double size = Constants.Field.size;
        return blue() ? poseFactory.of(size - p[0], size - p[1], p[2] + 180.0) : poseFactory.of(p[0], p[1], p[2]);
    }

    private void loadPoints() {
        double[][] p = points();
        start = pose(p[0]);
        path1 = pose(p[1]);
        point2 = pose(p[2]);
        point3 = pose(p[3]);
        point4 = pose(p[4]);
        point4Control1 = pose(p[5]);
        point5 = pose(p[6]);
        point6 = pose(p[7]);
        point7Start = pose(p[8]);
        point7 = pose(p[9]);
    }

    private AutoMechanisms mech;
    private double startedAt = 0.0;

    @Override
    public Pose getStartingPose() {
        if (start == null) loadPoints();   // BaseOpMode asks for this during init, before anything else here runs
        return start;
    }

    @Override
    public void init() {
        super.init();
        mech = new AutoMechanisms(robot, telemetry);
        mech.setTarget(firstTarget());
        // Nothing moves during INIT: the turret must not turn while the kickers are stowed (BaseTeleop
        // does not turn it then either).
    }

    @Override
    public void start() {
        mech.setKicker(Intake.KickerPos.IDLE);
        startedAt = getRuntime();
        super.start();
    }

    @Override
    public void loop() {
        super.loop();                  // follower update, then the scheduler
        mech.update(getRuntime());     // turret, flywheel, hood, intakes

        Pose pose = robot.drivetrain.pose();
        telemetry.addData("x, y, heading", "%.1f, %.1f, %.0f deg", pose.x(), pose.y(), Math.toDegrees(pose.heading()));
    }

    @Override
    public void stop() {
        if (mech != null) mech.stop();
        if (vision != null) vision.close();
        super.stop();   // AutoOpMode remembers where the robot ended, for the TeleOp
    }

    @Override
    public Command getAutoRoutine() {
        return sequential(
            // The steps below run until they are finished or the clock reaches the last seconds, whichever
            // comes first. Then the robot stops where it is and shoots one last time.
            race(steps(), lastSeconds()),
            instant(() -> {
                robot.drivetrain.hold(robot.drivetrain.pose());           // stop moving
                mech.setIntake(false);
            }),
            mech.shoot()
        );
    }

    /** Seconds since start was pressed. */
    private double clock() {
        return getRuntime() - startedAt;
    }

    /** Done when the clock reaches LAST_SHOT_AT_SECONDS. A moment before, it turns the turret to the hive. */
    private Command lastSeconds() {
        return sequential(
            waitUntil(() -> clock() >= LAST_SHOT_AT_SECONDS - 1.5),
            instant(() -> mech.setAiming(true)),
            waitUntil(() -> clock() >= LAST_SHOT_AT_SECONDS)
        );
    }

    private Command steps() {
        return sequential(
            SHOOT_PRELOAD_FIRST ? mech.shoot() : instant(() -> { }),      // 1st shots: the balls it starts with
            // Those shots tip the hive over, and every later shot is from the far side of the field: from
            // here on it aims at the hive's far cell.
            instant(() -> mech.setTarget(laterTarget())),

            // The front kicker goes down now and STAYS down until path 7: lowered early, it is already out
            // of the way when the robot reaches a flower (lowered at the flower, it came down onto it).
            instant(() -> mech.setKicker(Intake.KickerPos.DOWN_FRONT)),
            drive(path1()),                                                // to in front of the first flower

            drive(path2()),                                                // straight in to the flower
            mech.intakeFor(INTAKE_1_MS),

            drive(path3()),                                                // straight back out

            instant(() -> mech.prepareToShoot()),                          // spin up and aim during path 4
            drive(path4()),
            drive(path5()),                                                // straight in to the second flower
            // 2nd shots: here, not at the end of path 4. This is as far from the hive as the robot can
            // get on this line, and in the simulator those two inches decided whether the shots went in.
            mech.shoot(),

            instant(() -> mech.setAiming(true)),                           // keep the turret on the hive (flywheel off: there is
            mech.intakeFor(INTAKE_2_MS),                                   //  no gate, so it must not spin while intaking)
            mech.shoot(),                                                  // 3rd shots: from the same spot

            drive(path6()),                                                // straight back out

            instant(() -> mech.setKicker(Intake.KickerPos.IDLE)),         // kickers back up as path 7 starts, as at the start
            drive(path7())                                                 // to the loading zone
        );
    }

    /** Follow a path until its end, or until the robot is stuck against something. */
    private Command drive(Path path) {
        return race(follow(robot.drivetrain, path), stuck());
    }

    private double stuckSince, stuckX, stuckY, stuckHeading;

    /** Done once the robot has stood (nearly) still for STUCK_SECONDS. */
    private Command stuck() {
        return Command.build()
            .setStart(() -> {
                stuckSince = getRuntime();
                stuckX = robot.drivetrain.pose().x();
                stuckY = robot.drivetrain.pose().y();
                stuckHeading = robot.drivetrain.pose().heading();
            })
            .setDone(() -> {
                Pose now = robot.drivetrain.pose();
                double turned = Math.toDegrees(Math.atan2(Math.sin(now.heading() - stuckHeading), Math.cos(now.heading() - stuckHeading)));
                if (Math.hypot(now.x() - stuckX, now.y() - stuckY) > STUCK_INCHES || Math.abs(turned) > STUCK_DEGREES) {
                    // Still moving: measure again from here.
                    stuckSince = getRuntime();
                    stuckX = now.x();
                    stuckY = now.y();
                    stuckHeading = now.heading();
                }
                return getRuntime() - stuckSince > STUCK_SECONDS;
            });
    }

    public Path path1() {
        return Paths.line(start, path1).linear(start, path1);
    }

    public Path path2() {
        return Paths.line(path1, point2).tangent();
    }

    public Path path3() {
        return Paths.line(point2, point3).reverseTangent();
    }

    public Path path4() {
        return Paths.curve(point3, point4Control1, point4).tangent();
    }

    public Path path5() {
        return Paths.line(point4, point5).tangent();
    }

    public Path path6() {
        return Paths.line(point5, point6).reverseTangent();
    }

    public Path path7() {
        return Paths.line(point7Start, point7).linear(point7Start, point7);
    }
}
