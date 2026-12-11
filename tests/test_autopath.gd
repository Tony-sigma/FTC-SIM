extends SceneTree
## The team's seven-path autonomous (Pedro Pathing + Ivy), run for real against the sim:
##   godot --headless -s tests/test_autopath.gd
## Pedro Pathing reads the wall clock, and the sim's physics run in real time, so this takes 30 s.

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

	# Path 1: to the flower on the left wall, front lever down. The path's end is inside the flower, so
	# the robot stops against it; the autonomous must notice and carry on.
	ok = await wait_for(func(): return at.call().x < 20.0 and robot.lever_front_deg > 130.0, 8.0)
	check("path 1: drives towards the left-wall flower with the front lever down", ok, "at %.1f, %.1f, front lever %.0f deg" % [at.call().x, at.call().y, robot.lever_front_deg])
	ok = await wait_for(func(): return robot.intake_front_power > 0.5, 4.0)
	check("stuck against the flower, it gives the path up and runs the intakes there", ok and absf(at.call().y - 48.0) < 5.0 and at.call().x < 20.0,
		"intake %.1f at %.1f, %.1f" % [robot.intake_front_power, at.call().x, at.call().y])
	await wait_for(func(): return robot.intake_front_power < 0.5, 4.0)
	var collected: int = robot.held_total()
	check("it collects pollen from the flower", collected >= 2, "holding %d" % collected)

	# Paths 2 and 3: across to the far side with the levers swapped, and the second shots straight after
	# path 3. The first shots have tipped the hive, so the far cell is up, and from this spot they go in.
	var fired_before: int = robot.shots_fired
	ok = await wait_for(func(): return robot.lever_back_deg > 130.0 and robot.lever_front_deg < 20.0, 6.0)
	check("path 3: front lever up, back lever down, and no shot at the end of path 2", ok and robot.shots_fired == fired_before,
		"front %.0f back %.0f, fired %d" % [robot.lever_front_deg, robot.lever_back_deg, robot.shots_fired - fired_before])
	ok = await wait_for(func(): return robot.shots_fired - fired_before >= collected, 10.0)
	check("right after path 3 it shoots what it collected", ok and at.call().distance_to(Vector2(31.1, 120.4)) < 4.0,
		"fired %d of %d at %.1f, %.1f" % [robot.shots_fired - fired_before, collected, at.call().x, at.call().y])
	await steps(300)
	check("from that spot the balls go into the hive's far cell", field.cell_count("red", true) >= 1, "%d in the raised cell" % field.cell_count("red", true))

	# Path 4: on along the far side, with no shooting there any more.
	var fired_far: int = robot.shots_fired
	ok = await wait_for(func(): return at.call().distance_to(Vector2(47.5, 120.3)) < 5.0, 8.0)
	check("path 4: drives on without shooting", ok and robot.shots_fired == fired_far, "at %.1f, %.1f, fired %d" % [at.call().x, at.call().y, robot.shots_fired - fired_far])

	# Path 5: to the flower on the far wall.
	ok = await wait_for(func(): return at.call().y > 125.0, 6.0)
	check("path 5: drives to the far-wall flower with the front lever down again", ok and bridge.connected and robot.lever_front_deg > 130.0 and robot.lever_back_deg < 20.0,
		"at %.1f, %.1f, front %.0f back %.0f" % [at.call().x, at.call().y, robot.lever_front_deg, robot.lever_back_deg])
	# It collects there, and the last shots come straight after that intake, from the same spot. (The
	# feeders keep running from the intake into the shot, so what it collected is counted by what it fires.)
	var fired_last: int = robot.shots_fired
	var cell_before: int = field.cell_count("red", true)
	var flower_spot: Vector2 = at.call()
	ok = await wait_for(func(): return robot.shots_fired - fired_last >= 2, 9.0)
	check("it collects pollen from that flower too, and shoots it from right there before moving on", ok and at.call().distance_to(flower_spot) < 3.0,
		"fired %d, moved %.1f in" % [robot.shots_fired - fired_last, at.call().distance_to(flower_spot)])
	await wait_for(func(): return at.call().distance_to(flower_spot) > 6.0, 6.0)   # it has left for path 6
	var in_cell: int = field.cell_count("red", true)
	check("from that spot the balls go in", in_cell > cell_before, "%d in the raised cell, %d before" % [in_cell, cell_before])
	ok = await wait_for(func(): return at.call().distance_to(Vector2(10.3, 112.7)) < 6.0 and robot.lever_front_deg < 20.0 and robot.lever_back_deg < 20.0, 8.0)
	check("paths 6 and 7: drives to the parking spot with both levers up", ok, "at %.1f, %.1f, levers %.0f / %.0f" % [at.call().x, at.call().y, robot.lever_front_deg, robot.lever_back_deg])
	# The last three seconds: wherever it is, it stands still and shoots one last time.
	await wait_for(func(): return (Time.get_ticks_msec() - started_ms) / 1000.0 >= 28.0, 12.0)
	var stood: Vector2 = at.call()
	await steps(120)
	check("in the last three seconds it stands still with the shooter running, for one last shot", at.call().distance_to(stood) < 0.5 and robot.flywheel_rpm() > 1000.0 and robot.intake_front_power > 0.5,
		"moved %.2f in, flywheel %.0f rpm, feeders %.1f, at %.1f s" % [at.call().distance_to(stood), robot.flywheel_rpm(), robot.intake_front_power, (Time.get_ticks_msec() - started_ms) / 1000.0])
	check("the OpMode is still running, with no error", bridge.connected and bridge.phase == "run" and not runner.log_tail.contains("ERROR"), runner.log_tail.replace("\n", " | "))

	main.reset_all()
	await wait_for(func(): return not bridge.connected and not runner.is_running(), 5.0)
	print("\n%s" % ("ALL TESTS PASSED" if fails == 0 else "%d TEST(S) FAILED" % fails))
	runner.stop()
	quit(1 if fails > 0 else 0)
