package org.firstinspires.ftc.teamcode.opmodes.autos;

import com.pedropathing.api.PoseFactory;
import com.pedropathing.ivy.Command;
import com.pedropathing.math.Pose;
import com.pedropathing.math.Vector2D;
import com.qualcomm.robotcore.eventloop.opmode.Autonomous;

import org.firstinspires.ftc.teamcode.Constants;

/**
 * RED autonomous: just shoot. The robot does not drive. It turns the turret to the red hive from its
 * starting spot, spins the flywheel up, and shoots the balls it starts with. The camera is not used.
 */
@Autonomous(name = "Auto: Just Shoot (red)", group = "Autonomous")
public class AutoJustShoot extends RedAutoOpMode {

    /** Where the robot is placed: the same spot as the start of AutoPath (against the wall, the middle of the robot is about 10 in from it). */
    protected Pose startPose() {
        return PoseFactory.degrees().of(56, 10.1, 90);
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
        mech.setAiming(true);   // turn the turret to the hive while waiting for start
    }

    @Override
    public void init_loop() {
        mech.update(getRuntime());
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
    }

    @Override
    public Command getAutoRoutine() {
        return mech.shoot();
    }
}
