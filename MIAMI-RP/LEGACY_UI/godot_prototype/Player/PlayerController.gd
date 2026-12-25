class_name PlayerController
extends CharacterBody3D

## Standalone 3D Third-Person Player Controller (Godot 4.3+ Mobile).
## Supports multi-touch virtual joystick input and PC WASD/Arrows.
## Includes camera-relative 360° movement, coyote time, jump buffer,
## and procedural limb animation (idle / walk / run / jump / fall).

signal state_changed(new_state: String)

@export var walk_speed: float = 5.0
@export var run_speed: float = 9.2
@export var acceleration: float = 14.0
@export var air_acceleration: float = 6.0
@export var deceleration: float = 18.0
@export var jump_velocity: float = 7.6
@export var rotation_speed: float = 11.0
@export var coyote_time: float = 0.12
@export var jump_buffer_time: float = 0.12
@export var camera_rig_path: NodePath = NodePath("CameraRig")

@onready var _model: Node3D = $Model
@onready var _left_arm: Node3D = $Model/LeftArmPivot
@onready var _right_arm: Node3D = $Model/RightArmPivot
@onready var _left_leg: Node3D = $Model/LeftLegPivot
@onready var _right_leg: Node3D = $Model/RightLegPivot
@onready var _camera_rig: Node3D = get_node_or_null(camera_rig_path)

var _gravity: float = ProjectSettings.get_setting("physics/3d/default_gravity", 18.0)
var _touch_move: Vector2 = Vector2.ZERO
var _touch_sprint: bool = false
var _coyote_timer: float = 0.0
var _jump_buffer_timer: float = 0.0
var _anim_phase: float = 0.0
var _state: String = "idle"
var _model_base_y: float = 0.0

func _ready() -> void:
	if _model != null:
		_model_base_y = _model.position.y

func set_move_input(direction: Vector2) -> void:
	_touch_move = direction.limit_length(1.0)

func set_sprint(active: bool) -> void:
	_touch_sprint = active

func is_sprinting() -> bool:
	return _touch_sprint

func request_jump() -> void:
	_jump_buffer_timer = jump_buffer_time

func add_camera_look(delta_px: Vector2) -> void:
	if _camera_rig != null and _camera_rig.has_method("add_look_delta"):
		_camera_rig.add_look_delta(delta_px.x, delta_px.y)

func reset_camera() -> void:
	if _camera_rig != null and _camera_rig.has_method("reset_behind_yaw") and _model != null:
		_camera_rig.reset_behind_yaw(_model.rotation.y)

func get_state_name() -> String:
	return _state

func get_horizontal_speed() -> float:
	return Vector2(velocity.x, velocity.z).length()

func get_model_yaw() -> float:
	return _model.rotation.y if _model != null else rotation.y

func _physics_process(delta: float) -> void:
	# Coyote time & jump buffer
	if is_on_floor():
		_coyote_timer = coyote_time
	else:
		_coyote_timer = maxf(0.0, _coyote_timer - delta)
		velocity.y -= _gravity * delta

	if Input.is_action_just_pressed("jump"):
		_jump_buffer_timer = jump_buffer_time
	else:
		_jump_buffer_timer = maxf(0.0, _jump_buffer_timer - delta)

	if _jump_buffer_timer > 0.0 and _coyote_timer > 0.0:
		velocity.y = jump_velocity
		_jump_buffer_timer = 0.0
		_coyote_timer = 0.0

	# Merge touch joystick + keyboard input
	var input_vec := _touch_move
	if input_vec.length_squared() < 0.0025:
		input_vec = Input.get_vector("move_left", "move_right", "move_forward", "move_back")

	# Camera-relative horizontal direction
	var cam_yaw := _get_camera_yaw()
	var basis_yaw := Basis(Vector3.UP, cam_yaw)
	# Godot forward is -Z; joystick up gives input_vec.y = -1.
	var move_forward := basis_yaw * Vector3.FORWARD
	var move_right := basis_yaw * Vector3.RIGHT
	var world_dir := (move_right * input_vec.x) + (move_forward * (-input_vec.y))
	if world_dir.length() > 1.0:
		world_dir = world_dir.normalized()

	var sprint_active := _touch_sprint or Input.is_action_pressed("sprint")
	var target_speed := run_speed if sprint_active else walk_speed
	var accel := acceleration if is_on_floor() else air_acceleration

	if world_dir.length() > 0.05:
		var target_vx := world_dir.x * target_speed
		var target_vz := world_dir.z * target_speed
		velocity.x = move_toward(velocity.x, target_vx, accel * delta * 2.4)
		velocity.z = move_toward(velocity.z, target_vz, accel * delta * 2.4)
		if _model != null:
			# Character mesh faces -Z in local space
			var target_yaw := atan2(-world_dir.x, -world_dir.z)
			_model.rotation.y = lerp_angle(_model.rotation.y, target_yaw, clampf(rotation_speed * delta, 0.0, 1.0))
	else:
		var decel_rate := deceleration if is_on_floor() else 2.5
		velocity.x = move_toward(velocity.x, 0.0, decel_rate * delta)
		velocity.z = move_toward(velocity.z, 0.0, decel_rate * delta)

	# Keep player inside safety bounds if pushed out unexpectedly
	if global_position.y < -12.0:
		global_position = Vector3(0.0, 2.5, 24.0)
		velocity = Vector3.ZERO

	move_and_slide()
	_update_state_and_animation(delta, sprint_active)

func _get_camera_yaw() -> float:
	if _camera_rig != null and _camera_rig.has_method("get_yaw"):
		return float(_camera_rig.get_yaw())
	return rotation.y

func _update_state_and_animation(delta: float, sprint_active: bool) -> void:
	var h_speed := get_horizontal_speed()
	var next_state := "idle"
	if not is_on_floor():
		next_state = "jump" if velocity.y >= 0.0 else "fall"
	elif h_speed > 0.4:
		next_state = "run" if (sprint_active and h_speed > walk_speed + 0.8) else "walk"

	if next_state != _state:
		_state = next_state
		state_changed.emit(_state)

	if _left_arm == null or _right_arm == null or _left_leg == null or _right_leg == null or _model == null:
		return

	match _state:
		"walk", "run":
			var rate := 13.0 if _state == "run" else 8.5
			var swing := 0.82 if _state == "run" else 0.50
			var bob := 0.08 if _state == "run" else 0.04
			_anim_phase += delta * rate
			var s := sin(_anim_phase)
			_left_leg.rotation.x = s * swing
			_right_leg.rotation.x = -s * swing
			_left_arm.rotation.x = -s * swing * 0.85
			_right_arm.rotation.x = s * swing * 0.85
			_model.position.y = _model_base_y + absf(cos(_anim_phase)) * bob
		"jump":
			_left_leg.rotation.x = lerpf(_left_leg.rotation.x, 0.45, delta * 10.0)
			_right_leg.rotation.x = lerpf(_right_leg.rotation.x, -0.35, delta * 10.0)
			_left_arm.rotation.x = lerpf(_left_arm.rotation.x, -0.65, delta * 10.0)
			_right_arm.rotation.x = lerpf(_right_arm.rotation.x, -0.65, delta * 10.0)
			_model.position.y = lerpf(_model.position.y, _model_base_y, delta * 8.0)
		"fall":
			_left_leg.rotation.x = lerpf(_left_leg.rotation.x, -0.25, delta * 8.0)
			_right_leg.rotation.x = lerpf(_right_leg.rotation.x, 0.25, delta * 8.0)
			_left_arm.rotation.x = lerpf(_left_arm.rotation.x, -0.95, delta * 8.0)
			_right_arm.rotation.x = lerpf(_right_arm.rotation.x, -0.95, delta * 8.0)
			_model.position.y = lerpf(_model.position.y, _model_base_y, delta * 8.0)
		_:
			_anim_phase += delta * 2.2
			_left_leg.rotation.x = lerpf(_left_leg.rotation.x, 0.0, delta * 10.0)
			_right_leg.rotation.x = lerpf(_right_leg.rotation.x, 0.0, delta * 10.0)
			_left_arm.rotation.x = lerpf(_left_arm.rotation.x, sin(_anim_phase) * 0.05, delta * 6.0)
			_right_arm.rotation.x = lerpf(_right_arm.rotation.x, -sin(_anim_phase) * 0.05, delta * 6.0)
			_model.position.y = lerpf(_model.position.y, _model_base_y + sin(_anim_phase) * 0.015, delta * 6.0)
