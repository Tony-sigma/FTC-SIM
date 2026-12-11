package org.firstinspires.ftc.teamcode;

import com.pedropathing.api.Paths;
import com.pedropathing.api.PoseFactory;
import com.pedropathing.follower.Follower;
import com.pedropathing.ivy.Command;
import com.pedropathing.ivy.Scheduler;
import com.pedropathing.math.Pose;
import com.pedropathing.paths.Path;
import com.qualcomm.robotcore.eventloop.opmode.Autonomous;
import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;

import static com.pedropathing.ivy.Scheduler.schedule;
import static com.pedropathing.ivy.commands.Commands.instant;
import static com.pedropathing.ivy.commands.Commands.waitMs;
import static com.pedropathing.ivy.commands.Commands.waitUntil;
import static com.pedropathing.ivy.groups.Groups.race;
import static com.pedropathing.ivy.groups.Groups.sequential;
import static com.pedropathing.ivy.pedro.PedroCommands.follow;

/**
 * AUTONOMOUS with Pedro Pathing: drive the seven paths, working the levers, the intakes and the shooter
 * on the way. Needs Pedro Pathing 3 and Ivy in the project (Android Studio), plus a Constants class with
 * the follower's set-up. The simulator ships both libraries (java/libs), so this also runs there.
 *
 * What happens, in order:
 *   (start)        shoot the balls the robot starts with            <- SHOOT_PRELOAD_FIRST
 *   path 1         front lever goes DOWN as the path starts
 *   end of path 1  intake for INTAKE_1_MS
 *   path 2
 *   path 3         front lever back UP and back lever DOWN as the path starts; flywheel spins up and the
 *                  turret turns to the hive on the way
 *   end of path 3  shoot (now on the far side: at the hive's far cell, as every shot from here on)
 *   path 4
 *   path 5         front lever DOWN again and back lever UP as the path starts: the robot drives to this
 *                  flower front first, so it is the front lever that works it
 *   end of path 5  intake for INTAKE_2_MS, then shoot from right there
 *   path 6
 *   path 7         both levers back UP as the path starts
 *   last 3 seconds wherever it is by then: stop moving and shoot one last time   <- LAST_SHOT_AT_SECONDS
 *
 * The levers, intakes and shooter are run by BiobuzzMechanisms, with the robot settings from BiobuzzTeleOp.
 * The turret is aimed from the robot's position (Pedro Pathing's own), and the camera only corrects it.
 * The TeleOp that follows carries on from the position this autonomous ends at.
 */
@Autonomous(name = "AutoPath", group = "Autonomous")
public class AutoPath extends LinearOpMode {

    /** The robot starts with balls on board and cannot hold more than four, so they are shot before collecting. Set to false to skip that. */
    static final boolean SHOOT_PRELOAD_FIRST = true;
    /**
     * When the clock (seconds since start) reaches this, the robot stops wherever it is and shoots one
     * last time. Autonomous lasts 30 seconds, so 27 leaves the last three for that.
     */
    static final double LAST_SHOT_AT_SECONDS = 27.0;
    /** How long to run the intakes at the end of path 1 and of path 5, in milliseconds. */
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

    private final Pose start = poseFactory.of(56, 8, 90);
    private final Pose path1 = poseFactory.of(9.8787, 46.1467, 180);
    private final Pose point2 = poseFactory.of(29.6187, 45.9678, 179.4807);
    private final Pose point3 = poseFactory.of(31.1202, 118.3032, -91.1891);
    private final Pose point4 = poseFactory.of(47.5402, 118.2295, 179.7428);
    private final Pose point5 = poseFactory.of(47.2426, 133.202, 91.139);
    private final Pose point6 = poseFactory.of(47.2764, 111.5316, 90.0896);
    private final Pose point7 = poseFactory.of(9.7798, 110.5999, 1.4234);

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
            instant(() -> robot.setTargetCell(!BiobuzzTeleOp.startsWithAudienceCellUp())),

            instant(() -> robot.setFrontLever(true)),            // front lever down as path 1 starts
            drive(path1()),
            intakeFor(INTAKE_1_MS),                               // end of path 1

            drive(path2()),

            instant(() -> {                                       // as path 3 starts: front up, back down
                robot.setFrontLever(false);
                robot.setBackLever(true);
                robot.prepareToShoot();                           // flywheel and aim get ready during path 3
            }),
            drive(path3()),
            shoot(),                                              // 2nd shots: right after path 3

            drive(path4()),

            instant(() -> {                                       // as path 5 starts: front down again, back up
                robot.setFrontLever(true);                        // (the robot reaches this flower front first)
                robot.setBackLever(false);
                robot.prepareToShoot();                           // flywheel and aim get ready meanwhile (the gate holds the balls)
            }),
            drive(path5()),
            intakeFor(INTAKE_2_MS),                               // end of path 5
            shoot(),                                              // 3rd shots: from right there, before moving on

            drive(path6()),

            instant(() -> {                                       // as path 7 starts: both levers up, as at the start
                robot.setFrontLever(false);
                robot.setBackLever(false);
            }),
            drive(path7())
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
        Scheduler.reset();
        follower = Constants.create(hardwareMap);
        follower.setPose(start);
        follower.update();
        robot = new BiobuzzMechanisms(hardwareMap, telemetry);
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
        return Paths.line(path1, point2).reverseTangent();
    }

    public Path path3() {
        return Paths.line(point2, point3).reverseTangent();
    }

    public Path path4() {
        return Paths.line(point3, point4).reverseTangent();
    }

    public Path path5() {
        return Paths.line(point4, point5).tangent();
    }

    public Path path6() {
        return Paths.line(point5, point6).reverseTangent();
    }

    public Path path7() {
        return Paths.line(point6, point7).reverseTangent();
    }
}
