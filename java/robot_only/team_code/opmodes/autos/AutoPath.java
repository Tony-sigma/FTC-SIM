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
import com.qualcomm.robotcore.eventloop.opmode.Autonomous;

import org.firstinspires.ftc.teamcode.Constants;
import org.firstinspires.ftc.teamcode.Intake;

/**
 * RED autonomous: drive the seven paths, working the kickers, the intakes and the shooter on the way.
 *
 *   (start)        shoot the balls the robot starts with            <- SHOOT_PRELOAD_FIRST
 *   path 1         front kicker goes DOWN as the path starts
 *   end of path 1  intake for INTAKE_1_MS
 *   path 2
 *   path 3         front kicker back UP and back kicker DOWN as the path starts; flywheel spins up and
 *                  the turret turns to the hive on the way
 *   end of path 3  shoot (now on the far side: at the hive's far cell, as every shot from here on)
 *   path 4
 *   path 5         front kicker DOWN again (back kicker up) as the path starts: the robot drives to
 *                  this flower front first, so it is the front kicker that works it
 *   end of path 5  intake for INTAKE_2_MS, then shoot from right there
 *   path 6
 *   path 7         both kickers back UP as the path starts
 *   last 3 seconds wherever it is by then: stop moving and shoot one last time   <- LAST_SHOT_AT_SECONDS
 *
 * The turret is aimed from the robot's position (Turret.setTurretTarget). The camera is not used.
 */
@Autonomous(name = "AutoPath (red)", group = "Autonomous")
public class AutoPath extends RedAutoOpMode {

    // ---------------- settings ----------------
    /** The robot starts with four balls and cannot hold more, so they are shot before collecting. Set to false to skip that. */
    static final boolean SHOOT_PRELOAD_FIRST = true;
    /** How long to run the intakes at the end of path 1 and of path 5, in milliseconds. */
    static final double INTAKE_1_MS = 2500, INTAKE_2_MS = 2000;
    /** What the first shots (the balls it starts with) are aimed at: the audience-side cell of the red hive, the raised one when the match starts. */
    static final Vector2D FIRST_TARGET = Constants.Field.redHiveAudience;
    /**
     * What every later shot is aimed at: the hive's far cell. The first shots tip the hive over, so that
     * cell comes up, and all the later shots are taken from that side of the field. If the first shots
     * do NOT tip the hive, the later ones are wasted: this robot has no way to know.
     * (Constants.Field.getShootTarget is NOT used here: from the far side it returns the audience-side cell.)
     */
    static final Vector2D LATER_TARGET = Constants.Field.redHiveScoring;
    /**
     * When the clock (seconds since start) reaches this, the robot stops wherever it is and shoots one
     * last time. Autonomous lasts 30 seconds, so 27 leaves the last three for that.
     */
    static final double LAST_SHOT_AT_SECONDS = 27.0;
    /**
     * If the robot has moved less than STUCK_INCHES and turned less than STUCK_DEGREES for STUCK_SECONDS
     * while following a path, it is pushing against something (a flower, a wall, another robot): give the
     * path up and carry on with the next step. Without this the autonomous would wait there for ever.
     * (In the simulator the ends of paths 1 and 5 are several inches inside a flower, so this is needed.)
     */
    static final double STUCK_SECONDS = 0.6, STUCK_INCHES = 0.4, STUCK_DEGREES = 2.0;
    // -------------------------------------------

    private final PoseFactory poseFactory = PoseFactory.degrees();

    private final Pose start = poseFactory.of(56, 8, 90);
    private final Pose path1 = poseFactory.of(9.8787, 46.1467, 180);
    private final Pose point2 = poseFactory.of(29.6187, 45.9678, 179.4807);
    private final Pose point3 = poseFactory.of(31.1202, 118.3032, -91.1891);
    private final Pose point4 = poseFactory.of(47.5402, 118.2295, 179.7428);
    private final Pose point5 = poseFactory.of(47.2426, 133.202, 91.139);
    private final Pose point6 = poseFactory.of(47.2764, 111.5316, 90.0896);
    private final Pose point7 = poseFactory.of(9.7798, 110.5999, 1.4234);

    private AutoMechanisms mech;
    private double startedAt = 0.0;

    @Override
    public Pose getStartingPose() {
        return start;
    }

    @Override
    public void init() {
        super.init();
        mech = new AutoMechanisms(robot, telemetry);
        // Turn the turret to the hive while waiting for start, so the first shot does not wait for it.
        mech.setTarget(FIRST_TARGET);
        mech.setAiming(true);
    }

    @Override
    public void init_loop() {
        mech.update(getRuntime());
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
            instant(() -> mech.setTarget(LATER_TARGET)),

            instant(() -> mech.setKicker(Intake.KickerPos.DOWN_FRONT)),   // front kicker down as path 1 starts
            drive(path1()),
            mech.intakeFor(INTAKE_1_MS),                                   // end of path 1

            drive(path2()),

            instant(() -> mech.setKicker(Intake.KickerPos.DOWN_BACK)),    // as path 3 starts: front up, back down
            instant(() -> mech.prepareToShoot()),                          // spin up and aim during path 3
            drive(path3()),
            mech.shoot(),                                                  // 2nd shots: right after path 3

            drive(path4()),

            instant(() -> mech.setKicker(Intake.KickerPos.DOWN_FRONT)),   // as path 5 starts: front kicker down again
            instant(() -> mech.setAiming(true)),                           // turn the turret to the hive meanwhile (flywheel still off:
            drive(path5()),                                                //  there is no gate, so it must not spin while intaking)
            mech.intakeFor(INTAKE_2_MS),                                   // end of path 5
            mech.shoot(),                                                  // 3rd shots: from right there, before moving on

            drive(path6()),

            instant(() -> mech.setKicker(Intake.KickerPos.IDLE)),         // both kickers up as path 7 starts
            drive(path7())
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
