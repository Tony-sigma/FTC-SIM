package org.firstinspires.ftc.teamcode;

import com.qualcomm.robotcore.eventloop.opmode.Autonomous;
import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;

/**
 * AUTONOMOUS: just shoot. The robot does not drive. It spins the flywheel up, aims at our hive with the
 * camera, and shoots the balls it starts with. Then it switches the flywheel off and waits.
 *
 * Put the robot down exactly on its starting spot: START_X_IN, START_Y_IN and START_HEADING_DEG in
 * BiobuzzTeleOp (the same spot as the start of AutoPath). The turret is aimed from that position, so it
 * shoots with or without the camera; when the camera does see our hive it corrects the aim.
 *
 * It uses the robot settings in BiobuzzTeleOp (directions, servo positions, shot table).
 */
@Autonomous(name = "Auto: Just Shoot", group = "Biobuzz")
public class AutoJustShoot extends LinearOpMode {
    /** Wait this long after start before shooting, for example to let a partner go first. */
    static final double WAIT_BEFORE_SHOOTING_SECONDS = 0.0;

    @Override
    public void runOpMode() {
        BiobuzzMechanisms robot = new BiobuzzMechanisms(hardwareMap, telemetry);
        // The robot does not drive, so it is on its starting spot the whole time.
        robot.setPose(BiobuzzTeleOp.START_X_IN, BiobuzzTeleOp.START_Y_IN, Math.toRadians(BiobuzzTeleOp.START_HEADING_DEG));
        telemetry.addLine("Auto: Just Shoot. The robot will NOT drive.");
        telemetry.update();

        waitForStart();
        resetRuntime();

        // Spin up and look for the hive straight away, even while waiting.
        robot.prepareToShoot();
        while (opModeIsActive() && getRuntime() < WAIT_BEFORE_SHOOTING_SECONDS) {
            robot.update(getRuntime());
            telemetry.update();
        }

        robot.startShooting();
        while (opModeIsActive() && !robot.shootingDone()) {
            robot.update(getRuntime());
            telemetry.update();
        }

        // Done: everything off, and stay still until the period ends.
        robot.rest();
        while (opModeIsActive()) {
            robot.update(getRuntime());
            telemetry.addLine("Finished shooting.");
            telemetry.update();
        }
        robot.close();
    }
}
