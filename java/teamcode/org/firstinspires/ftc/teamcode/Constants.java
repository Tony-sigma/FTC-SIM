package org.firstinspires.ftc.teamcode;

import com.pedropathing.algorithm.Foresight;
import com.pedropathing.algorithm.ForesightConfig;
import com.pedropathing.controllers.Controller;
import com.pedropathing.follower.Follower;
import com.pedropathing.math.Matrix;
import com.pedropathing.math.Vector2D;
import com.pedropathing.revhub.drivetrains.Mecanum;
import com.pedropathing.revhub.drivetrains.MecanumConfig;
import com.pedropathing.revhub.localizers.PinpointConfig;
import com.pedropathing.revhub.localizers.PinpointLocalizer;
import com.qualcomm.hardware.gobilda.GoBildaPinpointDriver;
import com.qualcomm.robotcore.hardware.DcMotorSimple;
import com.qualcomm.robotcore.hardware.HardwareMap;
import org.firstinspires.ftc.robotcore.external.navigation.DistanceUnit;

/**
 * Pedro Pathing set-up for AutoPath: which motors drive, where the odometry pods are, and the tuning
 * numbers of the path follower. Pedro Pathing calls this file "Constants".
 *
 * The tuning numbers are the team's, from the real robot (their PedroConstants.java). The simulator's
 * robot is modelled on the real one, so they are used here as they are.
 */
public class Constants {

    public static MecanumConfig drivetrainConfig = new MecanumConfig(c -> {
        c.frontLeftName.set("frontLeft");
        c.frontRightName.set("frontRight");
        c.backLeftName.set("backLeft");
        c.backRightName.set("backRight");
        c.frontLeftDirection.set(DcMotorSimple.Direction.REVERSE);
        c.frontRightDirection.set(DcMotorSimple.Direction.FORWARD);
        c.backLeftDirection.set(DcMotorSimple.Direction.REVERSE);
        c.backRightDirection.set(DcMotorSimple.Direction.FORWARD);
    });

    public static PinpointConfig localizerConfig = new PinpointConfig(c -> {
        c.name.set("pinpoint");
        c.podType.set(GoBildaPinpointDriver.GoBildaOdometryPods.goBILDA_4_BAR_POD);
        c.xPodOffset.set(-5.173410130298044);
        c.yPodOffset.set(-3.540272149514026);
        c.xPodDirection.set(GoBildaPinpointDriver.EncoderDirection.FORWARD);
        c.yPodDirection.set(GoBildaPinpointDriver.EncoderDirection.FORWARD);
        c.globalDistanceUnit.set(DistanceUnit.INCH);
        c.offsetUnits.set(DistanceUnit.INCH);
    });

    public static ForesightConfig foresightConfig = new ForesightConfig(c -> {
        Controller primaryTranslationalForward = Controller.proportional(0.28872243725518576);
        Controller secondaryTranslationalForward = Controller.proportional(0.10667522576018207);
        Controller primaryTranslationalLateral = Controller.proportional(0.3940176977887841);
        Controller secondaryTranslationalLateral = Controller.proportional(0.1455790109861675);

        c.forwardTranslational.set(Controller.piecewise(secondaryTranslationalForward).put(2.5, primaryTranslationalForward));
        c.strafeTranslational.set(Controller.piecewise(secondaryTranslationalLateral).put(2.5, primaryTranslationalLateral));

        c.coast.set(Controller.proportionalFeedforward(0.018677903449211247));
        c.brake.set(Controller.proportionalFeedforward(0.01587621793182956));

        c.headingFeedback.set(Controller.proportional(4.238445297491658));
        c.headingBrakeCoefficients.set(Vector2D.cartesian(0.07619033319892117, -2.4045523023174387E-4));

        c.linearBrakeCoefficients.set(Matrix.diag(0.1273064241385191, 0.06171749292618555));
        c.quadraticBrakeCoefficients.set(Matrix.diag(9.645723650626094E-4, 0.0019076694587855758));

        c.maxAchievableForwardVelocity.set(57.40542781028397);
        c.maxAchievableStrafeVelocity.set(46.142271814764364);
        c.naturalForwardDeceleration.set(41.883855079019064);
        c.naturalStrafeDeceleration.set(80.07879574692741);
    });

    public static Follower create(HardwareMap h) {
        return new Follower(
            new PinpointLocalizer(h, localizerConfig),
            new Mecanum(h, drivetrainConfig),
            new Foresight(foresightConfig)
        );
    }
}
