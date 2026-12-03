package org.firstinspires.ftc.teamcode;

import com.qualcomm.robotcore.eventloop.opmode.Autonomous;
import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;

/**
 * AUTONOMOUS: just shoot. The robot does not drive. It spins the flywheel up, aims at our hive with the
 * camera, and shoots the balls it starts with. Then it switches the flywheel off and waits.
 *
 * Put the robot down where the camera can see our hive's raised cell. If the camera is missing, or has
 * not found the hive after a couple of seconds, it shoots anyway with the fixed turret, hood and speed
 * values at the top of BiobuzzMechanisms (BLIND_...), so set those for this starting spot.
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
