package org.firstinspires.ftc.teamcode;

import com.pedropathing.api.Paths;
import com.pedropathing.api.PoseFactory;
import com.pedropathing.follower.Follower;
import com.pedropathing.ivy.Command;
import com.pedropathing.ivy.Scheduler;
import com.pedropathing.math.Pose;
import com.pedropathing.paths.Path;
import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;

import static com.pedropathing.ivy.Scheduler.schedule;
import static com.pedropathing.ivy.commands.Commands.instant;
import static com.pedropathing.ivy.commands.Commands.waitMs;
import static com.pedropathing.ivy.commands.Commands.waitUntil;
import static com.pedropathing.ivy.groups.Groups.race;
import static com.pedropathing.ivy.groups.Groups.sequential;
import static com.pedropathing.ivy.pedro.PedroCommands.follow;

/**
 * The seven-path AUTONOMOUS with Pedro Pathing: everything except the points themselves. Each autonomous
 * on the Driver Station (AutoPath, AutoPath 2, and their blue versions) is a small file that gives this
 * its ten points and says whether it is for red or blue.
 *
 * Needs Pedro Pathing 3 and Ivy in the project (Android Studio), plus a Constants class with the
 * follower's set-up. The simulator ships both libraries (java/libs), so these also run there.
 *
 * What happens, in order:
 *   (start)        shoot the balls the robot starts with            <- SHOOT_PRELOAD_FIRST
 *   path 1         front lever DOWN as it starts (it stays down until path 7); to a spot in front of the
 *                  first flower
 *   path 2         straight in to the flower
 *   end of path 2  intake for INTAKE_1_MS
 *   path 3         straight back out
 *   path 4         the curve across to the other side; flywheel spins up and the turret turns to the hive
 *   path 5         straight in to the second flower
 *   end of path 5  shoot; then intake for INTAKE_2_MS; then shoot again
 *   path 6         straight back out
 *   path 7         front lever back UP as it starts; to the loading zone
 *   last 3 seconds wherever it is by then: stop moving and shoot one last time   <- LAST_SHOT_AT_SECONDS
 *
 * The robot reaches both flowers front first, so only the front lever is used.
 *
 * BLUE: the field is the same for both alliances turned half a turn about its middle, so a blue
 * autonomous uses the red points turned the same way: x becomes 144 - x, y becomes 144 - y, and the
 * heading gets 180 degrees added. This file does that; the points are always written as RED ones.
 *
 * The levers, intakes and shooter are run by BiobuzzMechanisms, with the robot settings from BiobuzzTeleOp.
 * The turret is aimed from the robot's position (Pedro Pathing's own), and the camera only corrects it.
 * The TeleOp that follows carries on from the position this autonomous ends at.
 */
public abstract class AutoPathBase extends LinearOpMode {

    /** true = for the blue alliance: every point is turned half a turn about the middle of the field. */
    protected abstract boolean blue();

    /**
     * The ten points of the route, written for RED, each {x, y, heading in degrees}, in this order:
     * start, path1, point2, point3, point4, point4Control1, point5, point6, point7Start, point7.
     */
    protected abstract double[][] points();

    /** The robot starts with balls on board and cannot hold more than four, so they are shot before collecting. Set to false to skip that. */
    static final boolean SHOOT_PRELOAD_FIRST = true;
    /**
     * When the clock (seconds since start) reaches this, the robot stops wherever it is and shoots one
     * last time. Autonomous lasts 30 seconds, so 27 leaves the last three for that.
     */
    static final double LAST_SHOT_AT_SECONDS = 27.0;
    /** How long to run the intakes at the first flower (end of path 2) and at the second (end of path 5), in milliseconds. */
    static final double INTAKE_1_MS = 2500, INTAKE_2_MS = 2000;
    /**
     * If the robot has moved less than STUCK_INCHES and turned less than STUCK_DEGREES for STUCK_SECONDS
     * while following a path, it is pushing against something (a flower, a wall, another robot): give the
     * path up and carry on with the next step. Without this the autonomous would wait there for ever.
     */
    static final double STUCK_SECONDS = 0.6, STUCK_INCHES = 0.4, STUCK_DEGREES = 2.0;

    private Follower follower;
    private BiobuzzMechanisms robot;

    private final PoseFactory poseFactory = PoseFactory.degrees();

    private Pose start, path1, point2, point3, point4, point4Control1, point5, point6, point7Start, point7;

    /** One point of the route as a Pedro Pathing pose, turned half a turn for blue. */
    private Pose pose(double[] p) {
        return blue() ? poseFactory.of(144.0 - p[0], 144.0 - p[1], p[2] + 180.0) : poseFactory.of(p[0], p[1], p[2]);
    }

    private String alliance() {
        return blue() ? "BLUE" : "RED";
    }

    /**
     * For the simulator only (the real robot never calls it): where this autonomous starts, {x, y, heading
     * in degrees}, so the simulator stands the robot there before INIT.
     */
    public double[] simStartPose() {
        double[] p = points()[0];
        return blue() ? new double[]{144.0 - p[0], 144.0 - p[1], p[2] + 180.0} : new double[]{p[0], p[1], p[2]};
    }

    // Autonomous routine
    public Command autoRoutine() {
        return sequential(
            // The steps below run until they are finished or the clock reaches the last seconds, whichever
            // comes first. Then the robot stops where it is and shoots one last time.
            race(steps(), lastSeconds()),
            instant(() -> {
                follower.hold(follower.pose());                   // stop moving
                robot.setIntake(false);
            }),
            shoot()
        );
    }

    /** Done when the clock reaches LAST_SHOT_AT_SECONDS. A moment before, it gets the flywheel and the aim ready. */
    private Command lastSeconds() {
        return sequential(
            waitUntil(() -> getRuntime() >= LAST_SHOT_AT_SECONDS - 1.5),
            instant(() -> robot.prepareToShoot()),
            waitUntil(() -> getRuntime() >= LAST_SHOT_AT_SECONDS)
        );
    }

    private Command steps() {
        return sequential(
            SHOOT_PRELOAD_FIRST ? shoot() : instant(() -> { }),   // 1st shots: the balls it starts with
            // Those shots tip the hive over, and every later shot is from the far side of the field: from
            // here on it aims at the hive's far cell. (The camera corrects this if it sees otherwise.)
            instant(() -> robot.setTargetCell(!BiobuzzTeleOp.startsWithAudienceCellUp(alliance()))),

            // The front lever goes down now and STAYS down until path 7: lowered early, it is already out
            // of the way when the robot reaches a flower (lowered at the flower, it came down onto it).
            instant(() -> robot.setFrontLever(true)),
            drive(path1()),                                       // to in front of the first flower

            drive(path2()),                                       // straight in to the flower
            intakeFor(INTAKE_1_MS),

            drive(path3()),                                       // straight back out

            instant(() -> robot.prepareToShoot()),                // flywheel and aim get ready during path 4
            drive(path4()),
            drive(path5()),                                       // straight in to the second flower
            // 2nd shots: here, not at the end of path 4. This is as far from the hive as the robot can
            // get on this line, and those two inches decide whether the shots go in.
            shoot(),

            instant(() -> robot.prepareToShoot()),                // flywheel and aim stay ready (the gate holds the balls)
            intakeFor(INTAKE_2_MS),                               // the lever is down, so the flower gives its pollen
            shoot(),                                              // 3rd shots: from the same spot

            drive(path6()),                                       // straight back out

            instant(() -> robot.setFrontLever(false)),           // lever back up as path 7 starts, as at the start
            drive(path7())                                        // to the loading zone
        );
    }

    /** Follow a path until its end, or until the robot is stuck against something. */
    private Command drive(Path path) {
        return race(follow(follower, path), stuck());
    }

    private double stuckSince, stuckX, stuckY, stuckHeading;

    /** Done once the robot has stood (nearly) still for STUCK_SECONDS. */
    private Command stuck() {
        return Command.build()
            .setStart(() -> {
                stuckSince = getRuntime();
                stuckX = follower.pose().x();
                stuckY = follower.pose().y();
                stuckHeading = follower.pose().heading();
            })
            .setDone(() -> {
                Pose now = follower.pose();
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

    /** Intakes on for a while, then off. The robot stays where the last path ended. */
    private Command intakeFor(double milliseconds) {
        return sequential(
            instant(() -> robot.setIntake(true)),
            waitMs(milliseconds),
            instant(() -> robot.setIntake(false))
        );
    }

    /** Aim, get the flywheel up to speed, feed the balls, then switch the shooter off again. */
    private Command shoot() {
        return Command.build()
            .setStart(() -> robot.startShooting())
            .setDone(() -> robot.shootingDone())
            .setEnd(endCondition -> robot.rest());
    }

    @Override
    public void runOpMode() {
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

        Scheduler.reset();
        follower = Constants.create(hardwareMap);
        follower.setPose(start);
        follower.update();
        robot = new BiobuzzMechanisms(hardwareMap, telemetry, alliance());
        robot.setPose(start.x(), start.y(), start.heading());

        waitForStart();
        resetRuntime();
        schedule(autoRoutine());

        while (opModeIsActive()) {
            follower.update();
            Scheduler.execute();
            // Tell the mechanisms where the robot is, so the turret is aimed from the robot's position.
            robot.setPose(follower.pose().x(), follower.pose().y(), follower.pose().heading());
            robot.update(getRuntime());   // levers, intakes, flywheel, turret, camera

            telemetry.addData("x", follower.pose().x());
            telemetry.addData("y", follower.pose().y());
            telemetry.addData("heading", follower.pose().heading());

            if (follower.currentPath() != null) {
                telemetry.addData("Current path distance remaining", follower.distanceToEndpoint());
                telemetry.addData("Path number", follower.pathIndex());
            }

            telemetry.update();
        }
        robot.close();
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
