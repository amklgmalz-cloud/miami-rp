extends SceneTree

## Real Godot 4.3+ headless scene smoke test.
## Run on PC/CI with Godot 4 installed:
##   godot4 --headless --path MIAMI-RP/GAME --script res://Tests/SmokeTest.gd

func _init() -> void:
	var packed := load("res://Scenes/MainWorld.tscn") as PackedScene
	if packed == null:
		printerr("FAIL: Could not load res://Scenes/MainWorld.tscn")
		quit(1)
		return

	var world := packed.instantiate()
	if world == null:
		printerr("FAIL: Could not instantiate MainWorld.tscn")
		quit(1)
		return

	root.add_child(world)
	await process_frame
	await physics_frame

	var city := world.get_node_or_null("TestCity")
	var player := world.get_node_or_null("Player") as PlayerController
	var cam := world.get_node_or_null("Player/CameraRig/SpringArm3D/Camera3D") as Camera3D
	var touch := world.get_node_or_null("HudLayer/MobileTouchControls") as MobileTouchControls

	if city == null:
		printerr("FAIL: TestCity node missing")
		quit(1)
		return
	if player == null:
		printerr("FAIL: Player node missing or wrong script type")
		quit(1)
		return
	if cam == null:
		printerr("FAIL: Third-person Camera3D missing")
		quit(1)
		return
	if touch == null:
		printerr("FAIL: MobileTouchControls missing")
		quit(1)
		return

	var start_pos := player.global_position
	var buildings := city.get_node_or_null("Buildings")
	if buildings == null or buildings.get_child_count() < 4:
		printerr("FAIL: Expected >= 4 3D buildings in TestCity")
		quit(1)
		return

	# Simulate forward joystick movement for 12 physics ticks
	player.set_move_input(Vector2(0.0, -1.0))
	for _i in range(12):
		await physics_frame
	player.set_move_input(Vector2.ZERO)

	if player.global_position.distance_to(start_pos) < 0.05:
		printerr("FAIL: Player did not move after joystick input")
		quit(1)
		return

	# Simulate camera touch drag
	var rig := world.get_node_or_null("Player/CameraRig")
	var yaw_before := float(rig.call("get_yaw"))
	player.add_camera_look(Vector2(120.0, -20.0))
	var yaw_after := float(rig.call("get_yaw"))
	if is_equal_approx(yaw_before, yaw_after):
		printerr("FAIL: Camera yaw did not update after look delta")
		quit(1)
		return

	print("PASS: MainWorld 3D scene loaded (%d buildings), player moved %.2fm, camera rotated %.3f rad" % [
		buildings.get_child_count(),
		player.global_position.distance_to(start_pos),
		absf(yaw_after - yaw_before),
	])
	quit(0)
