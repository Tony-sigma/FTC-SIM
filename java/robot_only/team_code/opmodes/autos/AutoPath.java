package org.firstinspires.ftc.teamcode.opmodes.autos;

import com.qualcomm.robotcore.eventloop.opmode.Autonomous;

import org.firstinspires.ftc.teamcode.Alliance;
import org.firstinspires.ftc.teamcode.Constants;

/**
 * RED autonomous, route 1: the seven paths with the wide curve across the field.
 * What the robot does on the way is in AutoPathBase; this file is only the points.
 */
@Autonomous(name = "AutoPath (red)", group = "Autonomous")
public class AutoPath extends AutoPathBase {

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
        {56, Constants.Drivetrain.height / 2, 90},            // start            (was 56, 8)
        {22.8152, 47.0174, 180},                               // path1: in front of the first flower
        {15.3, 47.3038, 178.744},                             // point2: at the first flower   (was x 9.7507)
        {22.5793, 46.9198, 178.2853},                          // point3: back out
        {46.9259, 124.0, 46.425},                              // point4: the far side          (was y 124.2215)
        {12.7424, 88.2939, 0},                                 // point4Control1: bends the curve of path 4
        {46.9067, 126.0, 90.1649},                             // point5: at the second flower  (was y 130.9124)
        {46.7625, 118.7994, 89.3182},                          // point6: back out
        {46.7625, 118.7994, 0},                                // point7Start
        {Constants.Drivetrain.height / 2 + 0.5, 110.3684, 0}, // point7: the loading zone      (was x 9.4857)
    };
}
