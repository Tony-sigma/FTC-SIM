package org.firstinspires.ftc.teamcode;

import com.qualcomm.robotcore.eventloop.opmode.Autonomous;

/**
 * BLUE autonomous, route 1: the points of AutoPath, turned half a turn about the middle of the field
 * (AutoPathBase does the turning). To change the route, change the points in AutoPath.
 */
@Autonomous(name = "AutoPath (blue)", group = "Autonomous")
public class AutoPathBlue extends AutoPathBase {

    @Override
    protected boolean blue() {
        return true;
    }

    @Override
    protected double[][] points() {
        return AutoPath.ROUTE;
    }
}
