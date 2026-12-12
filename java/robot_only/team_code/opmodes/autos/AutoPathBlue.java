package org.firstinspires.ftc.teamcode.opmodes.autos;

import com.qualcomm.robotcore.eventloop.opmode.Autonomous;

import org.firstinspires.ftc.teamcode.Alliance;

/**
 * BLUE autonomous, route 1: the points of AutoPath, turned half a turn about the middle of the field
 * (AutoPathBase does the turning). To change the route, change the points in AutoPath.
 */
@Autonomous(name = "AutoPath (blue)", group = "Autonomous")
public class AutoPathBlue extends AutoPathBase {

    @Override
    public Alliance getAlliance() {
        return Alliance.BLUE;
    }

    @Override
    protected double[][] points() {
        return AutoPath.ROUTE;
    }
}
