package org.firstinspires.ftc.teamcode.opmodes.autos;

import com.pedropathing.api.PoseFactory;
import com.pedropathing.ivy.Command;
import com.pedropathing.math.Pose;
import com.pedropathing.math.Vector2D;
import com.qualcomm.robotcore.eventloop.opmode.Autonomous;

import org.firstinspires.ftc.teamcode.Constants;
import org.firstinspires.ftc.teamcode.Intake;

/**
 * RED autonomous: just shoot. The robot does not drive. It turns the turret to the red hive from its
 * starting spot, spins the flywheel up, and shoots the balls it starts with. The camera is not used.
 */
@Autonomous(name = "Auto: Just Shoot (red)", group = "Autonomous")
public class AutoJustShoot extends RedAutoOpMode {

    /** Where the robot is placed: the same spot as the start of AutoPath, against the audience wall. */
    protected Pose startPose() {
        return PoseFactory.degrees().of(56, Constants.Drivetrain.height / 2, 90);
    }

    /** What it shoots at: the cell of our hive that is raised when the match starts. */
    protected Vector2D target() {
        return Constants.Field.redHiveAudience;
    }

    private AutoMechanisms mech;

    @Override
    public Pose getStartingPose() {
        return startPose();
    }

    @Override
    public void init() {
        super.init();
        mech = new AutoMechanisms(robot, telemetry);
        mech.setTarget(target());
        // Nothing moves during INIT: the turret must not turn while the kickers are stowed.
    }

    @Override
    public void start() {
        mech.setKicker(Intake.KickerPos.IDLE);
        super.start();
    }

    @Override
    public void loop() {
        super.loop();
        mech.update(getRuntime());
    }

    @Override
    public void stop() {
        if (mech != null) mech.stop();
        if (vision != null) vision.close();
        super.stop();   // AutoOpMode remembers where the robot ended, for the TeleOp
    }

    @Override
    public Command getAutoRoutine() {
        return mech.shoot();
    }
}
