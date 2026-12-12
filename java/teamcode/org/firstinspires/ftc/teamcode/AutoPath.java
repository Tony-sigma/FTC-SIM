package org.firstinspires.ftc.teamcode;

import com.qualcomm.robotcore.eventloop.opmode.Autonomous;

/**
 * RED autonomous, route 1: the seven paths with the wide curve across the field.
 * What the robot does on the way is in AutoPathBase; this file is only the points.
 */
@Autonomous(name = "AutoPath", group = "Autonomous")
public class AutoPath extends AutoPathBase {

    @Override
    protected boolean blue() {
        return false;
    }

    @Override
    protected double[][] points() {
        return ROUTE;
    }

    /**
     * The points, written for RED, each {x, y, heading in degrees}. They come from the Pedro Pathing
     * visualizer, with four of them moved (the visualizer's own numbers are in the comments):
     *  - start: y 8 would put the back of this 17.3 in long robot outside the field. Standing against the
     *    wall, the middle of the robot is about 10 in from it.
     *  - point2 and point5 (the flowers): the visualizer's points were INSIDE the flower, so the robot
     *    rammed it. These stop it about half an inch short, with the lever still reaching.
     *  - point4: moved a little further from the hive, to leave path 5 as a short straight run in to the
     *    flower. The shots are taken at point5, the furthest the robot can get from the hive on this
     *    line: closer, the hood cannot go steep enough and they fall short ("TOO CLOSE").
     *  - point7: moved 1 in off the wall, which it was pushing against.
     */
    static final double[][] ROUTE = {
        {56, 10.1, 90},                    // start            (was 56, 8)
        {22.8152, 47.0174, 180},           // path1: in front of the first flower
        {17.0, 47.3038, 178.744},          // point2: at the first flower   (was x 9.7507)
        {22.5793, 46.9198, 178.2853},      // point3: back out
        {46.9259, 125.0, 46.425},          // point4: the far side          (was y 124.2215)
        {12.7424, 88.2939, 0},             // point4Control1: bends the curve of path 4
        {46.9067, 127.2, 90.1649},         // point5: at the second flower  (was y 130.9124)
        {46.7625, 118.7994, 89.3182},      // point6: back out
        {46.7625, 118.7994, 0},            // point7Start
        {10.4, 110.3684, 0},               // point7: the loading zone      (was x 9.4857)
    };
}
