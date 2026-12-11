extends SceneTree
## The team's seven-path autonomous (Pedro Pathing + Ivy), run for real against the sim:
##   godot --headless -s tests/test_autopath.gd
## Pedro Pathing reads the wall clock, and the sim's physics run in real time, so this takes 25 s.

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

	# Paths 2 to 4: across to the far side, levers swapped on the way, then the second shots.
	ok = await wait_for(func(): return robot.lever_back_deg > 130.0 and robot.lever_front_deg < 20.0, 5.0)
	check("path 3: front lever up, back lever down", ok, "front %.0f back %.0f" % [robot.lever_front_deg, robot.lever_back_deg])
	var fired_before: int = robot.shots_fired
	ok = await wait_for(func(): return at.call().distance_to(Vector2(47.5, 120.3)) < 4.0, 8.0)
	check("path 4: arrives at the second shooting spot", ok, "at %.1f, %.1f" % [at.call().x, at.call().y])
	ok = await wait_for(func(): return robot.held_total() == 0, 6.0)
	await steps(180)
	# (Whether they go in is not checked: this spot is closer to the hive than the shot table reaches,
	# and the hood cannot go any steeper, so from here the shots are hit and miss.)
	check("there it shoots what it collected, with the turret turned to the hive's other cell", ok and robot.shots_fired - fired_before >= collected and absf(robot.turret_from_home_deg()) > 60.0,
		"fired %d of %d, turret %.0f deg, %d in the raised cell" % [robot.shots_fired - fired_before, collected, robot.turret_from_home_deg(), field.cell_count("red", true)])

	# Path 5: to the flower on the far wall.
	ok = await wait_for(func(): return at.call().y > 125.0, 6.0)
	check("path 5: drives to the far-wall flower with the front lever down again", ok and bridge.connected and robot.lever_front_deg > 130.0 and robot.lever_back_deg < 20.0,
		"at %.1f, %.1f, front %.0f back %.0f" % [at.call().x, at.call().y, robot.lever_front_deg, robot.lever_back_deg])
	await wait_for(func(): return robot.intake_front_power > 0.5, 4.0)
	await wait_for(func(): return robot.intake_front_power < 0.5, 4.0)
	check("it collects pollen from that flower too", robot.held_total() >= 2, "holding %d" % robot.held_total())
	# The last shots come straight after that intake, from the same spot; then it parks without shooting.
	var held_last: int = robot.held_total()
	var fired_last: int = robot.shots_fired
	var flower_spot: Vector2 = at.call()
	ok = await wait_for(func(): return robot.shots_fired - fired_last >= held_last, 7.0)
	check("then it shoots from right there, before moving on", ok and at.call().distance_to(flower_spot) < 2.0,
		"fired %d of %d, moved %.1f in" % [robot.shots_fired - fired_last, held_last, at.call().distance_to(flower_spot)])
	await wait_for(func(): return at.call().distance_to(flower_spot) > 6.0, 6.0)   # it has left for path 6
	var in_cell: int = field.cell_count("red", true)
	check("from that spot the balls go in", in_cell >= 1, "%d in the raised cell" % in_cell)
	var fired_parking: int = robot.shots_fired
	ok = await wait_for(func(): return at.call().distance_to(Vector2(10.3, 112.7)) < 4.0, 8.0)
	check("paths 6 and 7: parks with both levers up, without shooting again", ok and robot.shots_fired == fired_parking and robot.lever_front_deg < 20.0 and robot.lever_back_deg < 20.0,
		"at %.1f, %.1f, fired %d on the way, levers %.0f / %.0f" % [at.call().x, at.call().y, robot.shots_fired - fired_parking, robot.lever_front_deg, robot.lever_back_deg])
	check("the OpMode is still running, with no error", bridge.connected and bridge.phase == "run" and not runner.log_tail.contains("ERROR"), runner.log_tail.replace("\n", " | "))

	main.reset_all()
	await wait_for(func(): return not bridge.connected and not runner.is_running(), 5.0)
	print("\n%s" % ("ALL TESTS PASSED" if fails == 0 else "%d TEST(S) FAILED" % fails))
	runner.stop()
	quit(1 if fails > 0 else 0)
