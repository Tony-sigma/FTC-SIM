package org.firstinspires.ftc.teamcode.opmodes.autos;

import com.qualcomm.robotcore.eventloop.opmode.Autonomous;

import org.firstinspires.ftc.teamcode.Alliance;

/**
 * BLUE autonomous, route 2: the points of AutoPath2, turned half a turn about the middle of the field
 * (AutoPathBase does the turning). To change the route, change the points in AutoPath2.
 */
@Autonomous(name = "AutoPath 2 (blue)", group = "Autonomous")
public class AutoPath2Blue extends AutoPathBase {

    @Override
    public Alliance getAlliance() {
        return Alliance.BLUE;
    }

    @Override
    protected double[][] points() {
        return AutoPath2.ROUTE;
    }
}
