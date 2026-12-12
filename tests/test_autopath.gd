extends SceneTree
## The team's seven-path autonomous (Pedro Pathing + Ivy), run for real against the sim:
##   godot --headless -s tests/test_autopath.gd
## Pedro Pathing reads the wall clock, and the sim's physics run in real time, so this takes about
## two and a half minutes: four autonomous runs of 30 s each.

var fails := 0

func check(name: String, ok: bool, detail := "") -> void:
	print(("  PASS  " if ok else "  FAIL  ") + name + ("   " + detail if detail != "" else ""))
	if not ok:
		fails += 1

func steps(n: int) -> void:
	for i in n:
		await physics_frame

func wait_for(cond: Callable, seconds: float) -> bool:
	var t := 0.0
	while t < seconds:
		if cond.call():
			return true
		await steps(12)
		t += 0.1
	return cond.call()

func _initialize() -> void:
	_run.call_deferred()

func _run() -> void:
	var main = load("res://scenes/main.tscn").instantiate()
	root.get_node("Config").realism_scale = 0.0   # exact, repeatable physics
	root.add_child(main)
	await steps(10)
	var robot = main.robot
	var bridge = main.bridge
	var runner = main.java_runner
	var field = main.field
	# Where the robot is in the coordinates of the paths (inches from the field's corner).
	var at := func() -> Vector2: return Vector2(robot.get_pose_ftc().x + 72.0, robot.get_pose_ftc().y + 72.0)

	var names: Array = runner.scan_opmodes().map(func(o): return o["name"])
	check("AutoPath is in the list of OpModes", names.has("AutoPath"), str(names))
	runner.launch("AutoPath")
	var ok: bool = await wait_for(func(): return bridge.connected and bridge.phase == "init", 90.0)
	check("AutoPath compiles with Pedro Pathing and Ivy, and waits in INIT", ok and not runner.log_tail.contains("EXCLUDED"), runner.log_tail.replace("\n", " | "))
	var p0: Vector2 = at.call()
	var loaded: int = robot.held_total()
	main._start_pressed()
	var started_ms: int = Time.get_ticks_msec()

	# The balls it starts with, shot from the starting spot: two of them tip the hive over.
	ok = await wait_for(func(): return field.tips["red"] == 1, 8.0)
	check("first it shoots its four balls without driving, and the hive tips", ok and robot.shots_fired >= loaded and at.call().distance_to(p0) < 1.0,
		"fired %d of %d, hive tips %d, moved %.1f in" % [robot.shots_fired, loaded, field.tips["red"], at.call().distance_to(p0)])

	# The front lever goes down as path 1 starts, long before the flower, and stays down until path 7.
	ok = await wait_for(func(): return robot.lever_front_deg > 130.0, 8.0)
	check("the front lever is down early, while the robot is still far from the flower", ok and at.call().x > 28.0, "lever %.0f deg at %.1f, %.1f" % [robot.lever_front_deg, at.call().x, at.call().y])
	# Paths 1 and 2: to the flower on the left wall. The point stops the robot just short
	# of the flower (the visualizer's own point was inside it, and the robot rammed the flower).
	ok = await wait_for(func(): return robot.intake_front_power > 0.5 and at.call().x < 20.0, 9.0)
	check("paths 1 and 2: stops just short of the first flower, front lever down, and runs the intakes", ok and at.call().distance_to(Vector2(17.0, 47.3)) < 1.0 and robot.lever_front_deg > 100.0,
		"at %.1f, %.1f, front lever %.0f deg" % [at.call().x, at.call().y, robot.lever_front_deg])
	await wait_for(func(): return robot.intake_front_power < 0.5, 4.0)
	var collected: int = robot.held_total()
	check("it collects pollen from the flower", collected >= 2, "holding %d" % collected)

	# Paths 3, 4 and 5: back out, the curve across to the far side, and in to the second flower. The
	# second shots are taken there, as far from the hive as the robot can get on that line.
	var fired_before: int = robot.shots_fired
	ok = await wait_for(func(): return at.call().y > 100.0, 8.0)
	check("paths 3 and 4: across to the far side without shooting, the front lever still down", ok and robot.shots_fired == fired_before and robot.lever_front_deg > 130.0,
		"at %.1f, %.1f, fired %d, front lever %.0f" % [at.call().x, at.call().y, robot.shots_fired - fired_before, robot.lever_front_deg])
	ok = await wait_for(func(): return robot.shots_fired - fired_before >= collected, 9.0)
	check("at the end of path 5 it stops just short of the second flower and shoots what it collected", ok and at.call().distance_to(Vector2(46.9, 127.2)) < 1.0,
		"fired %d of %d at %.1f, %.1f" % [robot.shots_fired - fired_before, collected, at.call().x, at.call().y])
	# The lever is already down, so this flower gives its pollen straight away and that is shot from the
	# same spot: by the time the robot leaves, more has gone into the hive than it brought along.
	var in_cell := 0
	for i in 150:
		if at.call().distance_to(Vector2(46.9, 127.2)) > 4.0:
			break   # it has left for path 6
		in_cell = maxi(in_cell, field.cell_count("red", true))
		await steps(12)
	check("from there the balls go into the hive's far cell, the second flower's pollen too", in_cell > collected and robot.lever_front_deg > 100.0,
		"%d in the raised cell (it brought %d), front lever %.0f deg" % [in_cell, collected, robot.lever_front_deg])

	# Paths 6 and 7: back out and to the loading zone; the lever goes back up as path 7 starts.
	ok = await wait_for(func(): return at.call().distance_to(Vector2(10.4, 110.4)) < 3.0 and robot.lever_front_deg < 20.0 and robot.lever_back_deg < 20.0, 8.0)
	check("paths 6 and 7: drives to the loading zone with both levers up", ok, "at %.1f, %.1f, levers %.0f / %.0f" % [at.call().x, at.call().y, robot.lever_front_deg, robot.lever_back_deg])
	# The last three seconds: wherever it is, it stands still and shoots one last time.
	await wait_for(func(): return (Time.get_ticks_msec() - started_ms) / 1000.0 >= 28.0, 12.0)
	var stood: Vector2 = at.call()
	await steps(120)
	check("in the last three seconds it stands still with the shooter running, for one last shot", at.call().distance_to(stood) < 0.5 and robot.flywheel_rpm() > 1000.0 and robot.intake_front_power > 0.5,
		"moved %.2f in, flywheel %.0f rpm, feeders %.1f, at %.1f s" % [at.call().distance_to(stood), robot.flywheel_rpm(), robot.intake_front_power, (Time.get_ticks_msec() - started_ms) / 1000.0])
	check("the OpMode is still running, with no error", bridge.connected and bridge.phase == "run" and not runner.log_tail.contains("ERROR"), runner.log_tail.replace("\n", " | "))

	main.reset_all()
	await wait_for(func(): return not bridge.connected and not runner.is_running(), 5.0)

	# ---- The other three: route 2, and both routes for BLUE (the red points turned half a turn) ----
	# Each says where it starts, and the simulator stands the robot there. Whole run each time: the hive
	# of its own colour must tip, more must go into the raised cell afterwards, and it must end in its
	# own loading zone.
	for other in [["AutoPath 2", "red", Vector2(58.8, 10.1), 90.0, Vector2(10.4, 110.4)],
			["AutoPath (blue)", "blue", Vector2(88.0, 133.9), -90.0, Vector2(133.6, 33.6)],
			["AutoPath 2 (blue)", "blue", Vector2(85.2, 133.9), -90.0, Vector2(133.6, 33.6)]]:
		var title: String = other[0]
		var colour: String = other[1]
		runner.launch(title)
		ok = await wait_for(func(): return bridge.connected and bridge.phase == "init", 90.0)
		await steps(60)
		var stands: Vector2 = at.call()
		check("%s: compiles, and the robot stands on its own starting spot" % title, ok and stands.distance_to(other[2]) < 0.5 and absf(wrapf(robot.get_pose_ftc().z - float(other[3]), -180.0, 180.0)) < 2.0,
			"at %.1f, %.1f facing %.0f | %s" % [stands.x, stands.y, robot.get_pose_ftc().z, runner.log_tail.replace("\n", " | ")])
		main._start_pressed()
		var most_in_cell := 0
		var tipped_at := -1.0
		for i in 300:   # 30 s
			await steps(12)
			if field.tips[colour] >= 1 and tipped_at < 0.0:
				tipped_at = i / 10.0
			if tipped_at >= 0.0:
				most_in_cell = maxi(most_in_cell, field.cell_count(colour, true))
		check("%s: the first shots tip the %s hive" % [title, colour], tipped_at >= 0.0 and tipped_at < 8.0, "tipped after %.1f s" % tipped_at)
		check("%s: later shots go into the cell that came up" % title, most_in_cell >= 2 or field.tips[colour] >= 2, "%d in the raised cell at most, %d tips" % [most_in_cell, field.tips[colour]])
		check("%s: ends in its loading zone, lever up, still running" % title, at.call().distance_to(other[4]) < 4.0 and robot.lever_front_deg < 20.0 and bridge.connected and not runner.log_tail.contains("ERROR"),
			"at %.1f, %.1f, lever %.0f | %s" % [at.call().x, at.call().y, robot.lever_front_deg, runner.log_tail.replace("\n", " | ")])
		main.reset_all()
		await wait_for(func(): return not bridge.connected and not runner.is_running(), 5.0)

	print("\n%s" % ("ALL TESTS PASSED" if fails == 0 else "%d TEST(S) FAILED" % fails))
	runner.stop()
	quit(1 if fails > 0 else 0)
