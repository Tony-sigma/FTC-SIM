package org.firstinspires.ftc.teamcode.opmodes.autos;

import com.qualcomm.robotcore.eventloop.opmode.Autonomous;

import org.firstinspires.ftc.teamcode.Alliance;
import org.firstinspires.ftc.teamcode.Constants;

/**
 * RED autonomous, route 2: the same as AutoPath, but starting 2.8 in further from the left wall and
 * with a tighter curve across the field (path 4).
 * What the robot does on the way is in AutoPathBase; this file is only the points.
 */
@Autonomous(name = "AutoPath 2 (red)", group = "Autonomous")
public class AutoPath2 extends AutoPathBase {

    @Override
    public Alliance getAlliance() {
        return Alliance.RED;
    }

    @Override
    protected double[][] points() {
        return ROUTE;
    }

    /**
     * The points, written for RED, each {x, y, heading in degrees}, in inches from the walls. They come
     * from the Pedro Pathing visualizer, with five numbers changed (the visualizer's own are in the
     * comments). The visualizer draws the field 144 in wide; the real one is about 141, so its points
     * near the far wall are about 3 in too far. CHECK THESE ON THE REAL FIELD.
     *  - start: against the audience wall, so y is half the robot's length.
     *  - point2 and point5 (the flowers): the visualizer's points were INSIDE the flower, so the robot
     *    rammed it. A flower sticks out about 6.3 in from its wall; these stop the robot's front about
     *    half an inch short of it.
     *  - point4: kept a couple of inches before point5, so path 5 is a short straight run in.
     *  - point7: against the left wall with half an inch to spare, not pushing into it.
     */
    static final double[][] ROUTE = {
        {58.8229, Constants.Drivetrain.height / 2, 90},            // start            (was 58.8229, 8.2434)
        {22.8152, 47.0174, 180},                               // path1: in front of the first flower
        {15.3, 47.1711, 179.1751},                             // point2: at the first flower   (was x 12.14)
        {22.5793, 46.9198, 178.621},                          // point3: back out
        {46.9259, 124.0, 59.7943},                              // point4: the far side          (was y 124.2215)
        {24.91, 86.403, 0},                                 // point4Control1: bends the curve of path 4
        {46.9067, 126.0, 90.2109},                             // point5: at the second flower  (was y 129.4523)
        {46.7625, 118.7994, 89.2248},                          // point6: back out
        {46.7625, 118.7994, 0},                                // point7Start
        {Constants.Drivetrain.height / 2 + 0.5, 110.3684, 0}, // point7: the loading zone      (was x 9.4857)
    };
}
