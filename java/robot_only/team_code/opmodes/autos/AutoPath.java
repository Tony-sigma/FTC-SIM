package org.firstinspires.ftc.teamcode.opmodes.autos;

import static com.pedropathing.ivy.commands.Commands.instant;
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
 *   path 3         front kicker back UP and back kicker DOWN as the path starts
 *   path 4         flywheel spins up and the turret turns to the hive on the way
 *   end of path 4  shoot
 *   path 5         front kicker DOWN again (back kicker up) as the path starts: the robot drives to
 *                  this flower front first, so it is the front kicker that works it
 *   end of path 5  intake for INTAKE_2_MS, then shoot from right there
 *   path 6
 *   path 7         both kickers back UP as the path starts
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
    /** What the first shots are aimed at: at the start of a match the audience-side cell of the red hive is the raised one. */
    static final Vector2D FIRST_TARGET = Constants.Field.redHiveAudience;
    /**
     * What the shots after path 4 and after the second intake (end of path 5) are aimed at. The first shots tip the hive over, so its other
     * cell comes up, and the robot is then on that cell's side of the field.
     * (Constants.Field.getShootTarget is NOT used here: from these spots it returns the other cell.)
     */
    static final Vector2D LATER_TARGET = Constants.Field.redHiveScoring;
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
            SHOOT_PRELOAD_FIRST ? mech.shoot() : instant(() -> { }),
            instant(() -> mech.setTarget(LATER_TARGET)),

            instant(() -> mech.setKicker(Intake.KickerPos.DOWN_FRONT)),   // front kicker down as path 1 starts
            drive(path1()),
            mech.intakeFor(INTAKE_1_MS),                                   // end of path 1

            drive(path2()),

            instant(() -> mech.setKicker(Intake.KickerPos.DOWN_BACK)),    // as path 3 starts: front up, back down
            drive(path3()),

            instant(() -> mech.prepareToShoot()),                          // spin up and aim during path 4
            drive(path4()),
            mech.shoot(),                                                  // end of path 4

            instant(() -> mech.setKicker(Intake.KickerPos.DOWN_FRONT)),   // as path 5 starts: front kicker down again
            instant(() -> mech.setAiming(true)),                           // turn the turret to the hive meanwhile (flywheel still off:
            drive(path5()),                                                //  there is no gate, so it must not spin while intaking)
            mech.intakeFor(INTAKE_2_MS),                                   // end of path 5
            mech.shoot(),                                                  // and shoot from right there, before moving on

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
