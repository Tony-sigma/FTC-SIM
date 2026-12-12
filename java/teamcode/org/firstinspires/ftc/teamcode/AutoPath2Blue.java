package org.firstinspires.ftc.teamcode;

import com.qualcomm.robotcore.eventloop.opmode.Autonomous;

/**
 * BLUE autonomous, route 2: the points of AutoPath 2, turned half a turn about the middle of the field
 * (AutoPathBase does the turning). To change the route, change the points in AutoPath2.
 */
@Autonomous(name = "AutoPath 2 (blue)", group = "Autonomous")
public class AutoPath2Blue extends AutoPathBase {

    @Override
    protected boolean blue() {
        return true;
    }

    @Override
    protected double[][] points() {
        return AutoPath2.ROUTE;
    }
}
