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
 *   path 1         front kicker DOWN as it starts (it stays down until path 7); to a spot in front of
 *                  the first flower (left wall)
 *   path 2         straight in to the flower
 *   end of path 2  intake for INTAKE_1_MS
 *   path 3         straight back out
 *   path 4         the curve across to the far side; flywheel spins up and the turret turns to the hive
 *   path 5         straight in to the second flower (far wall)
 *   end of path 5  shoot; then intake for INTAKE_2_MS; then shoot again
 *   path 6         straight back out
 *   path 7         kickers back UP as it starts; to the loading zone
 *   last 3 seconds wherever it is by then: stop moving and shoot one last time   <- LAST_SHOT_AT_SECONDS
 *
 * The robot reaches both flowers front first, so only the front kicker is used.
 * The turret is aimed from the robot's position (Turret.setTurretTarget). The camera is not used.
 */
@Autonomous(name = "AutoPath (red)", group = "Autonomous")
public class AutoPath extends RedAutoOpMode {

    // ---------------- settings ----------------
    /** The robot starts with four balls and cannot hold more, so they are shot before collecting. Set to false to skip that. */
    static final boolean SHOOT_PRELOAD_FIRST = true;
    /** How long to run the intakes at the first flower (end of path 2) and at the second (end of path 5), in milliseconds. */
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
     */
    static final double STUCK_SECONDS = 0.6, STUCK_INCHES = 0.4, STUCK_DEGREES = 2.0;
    // -------------------------------------------

    private final PoseFactory poseFactory = PoseFactory.degrees();

    // The points come from the Pedro Pathing visualizer, with four of them moved after trying the
    // autonomous in the simulator (the visualizer's own numbers are in the comments). CHECK THEM ON THE
    // REAL FIELD: the simulator's robot and field are a model, not a measurement.
    //  - start: y 8 would put the back of a 17.3 in long robot outside the field. Standing against the
    //    wall, the middle of the robot is about 10 in from it. Use the real distance.
    //  - point2 and point5 (the flowers): the visualizer's points were 7 and 4 in INSIDE the flower, so
    //    the robot rammed it. These stop it about half an inch short.
    //  - point4: moved a little further from the hive, to leave path 5 as a short straight run in to the
    //    flower. The shots are taken at point5, the furthest the robot can get from the hive on this line.
    //  - point7: moved 1 in off the wall, which it was pushing against.
    private final Pose start = poseFactory.of(56, 10.1, 90);                       // was 56, 8
    private final Pose path1 = poseFactory.of(22.8152, 47.0174, 180);
    private final Pose point2 = poseFactory.of(17.0, 47.3038, 178.744);             // was x 9.7507
    private final Pose point3 = poseFactory.of(22.5793, 46.9198, 178.2853);
    private final Pose point4 = poseFactory.of(46.9259, 125.0, 46.425);             // was y 124.2215
    private final Pose point4Control1 = poseFactory.of(12.7424, 88.2939, 0);
    private final Pose point5 = poseFactory.of(46.9067, 127.2, 90.1649);            // was y 130.9124
    private final Pose point6 = poseFactory.of(46.7625, 118.7994, 89.3182);
    private final Pose point7Start = poseFactory.of(46.7625, 118.7994, 0);
    private final Pose point7 = poseFactory.of(10.4, 110.3684, 0);                  // was x 9.4857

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
