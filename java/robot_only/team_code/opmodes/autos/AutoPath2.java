package org.firstinspires.ftc.teamcode.opmodes.autos;

import com.qualcomm.robotcore.eventloop.opmode.Autonomous;

import org.firstinspires.ftc.teamcode.Alliance;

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
     * The points, written for RED, each {x, y, heading in degrees}. They come from the Pedro Pathing
     * visualizer, with four of them moved after trying the autonomous in the simulator (the visualizer's
     * own numbers are in the comments). CHECK THEM ON THE REAL FIELD: the simulator's robot and field are
     * a model, not a measurement.
     *  - start: y 8 would put the back of a 17.3 in long robot outside the field. Standing against the
     *    wall, the middle of the robot is about 10 in from it. Use the real distance.
     *  - point2 and point5 (the flowers): the visualizer's points were INSIDE the flower, so the robot
     *    rammed it. These stop it about half an inch short.
     *  - point4: moved a little further from the hive, to leave path 5 as a short straight run in to the
     *    flower. The shots are taken at point5, the furthest the robot can get from the hive on this line.
     *  - point7: moved 1 in off the wall, which it was pushing against.
     */
    static final double[][] ROUTE = {
        {58.8229, 10.1, 90},               // start            (was 58.8229, 8.2434)
        {22.8152, 47.0174, 180},           // path1: in front of the first flower
        {17.0, 47.1711, 179.1751},         // point2: at the first flower   (was x 12.14)
        {22.5793, 46.9198, 178.621},       // point3: back out
        {46.9259, 125.0, 59.7943},         // point4: the far side          (was y 124.2215)
        {24.91, 86.403, 0},                // point4Control1: bends the curve of path 4
        {46.9067, 127.2, 90.2109},         // point5: at the second flower  (was y 129.4523)
        {46.7625, 118.7994, 89.2248},      // point6: back out
        {46.7625, 118.7994, 0},            // point7Start
        {10.4, 110.3684, 0},               // point7: the loading zone      (was x 9.4857)
    };
}
