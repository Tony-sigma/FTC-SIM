package org.firstinspires.ftc.teamcode.opmodes.autos;

import com.pedropathing.api.PoseFactory;
import com.pedropathing.math.Pose;
import com.pedropathing.math.Vector2D;
import com.qualcomm.robotcore.eventloop.opmode.Autonomous;

import org.firstinspires.ftc.teamcode.Alliance;
import org.firstinspires.ftc.teamcode.Constants;

/**
 * BLUE autonomous: just shoot. The same as "Auto: Just Shoot (red)", from the blue starting spot (the
 * red one turned half a turn about the middle of the field) at the blue hive.
 */
@Autonomous(name = "Auto: Just Shoot (blue)", group = "Autonomous")
public class AutoJustShootBlue extends AutoJustShoot {

    @Override
    public Alliance getAlliance() {
        return Alliance.BLUE;
    }

    @Override
    protected Pose startPose() {
        return PoseFactory.degrees().of(Constants.Field.size - 56, Constants.Field.size - Constants.Drivetrain.height / 2, 90 + 180);
    }

    @Override
    protected Vector2D target() {
        return Constants.Field.blueHiveAudience;
    }
}
