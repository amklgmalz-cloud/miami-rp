class_name ThirdPersonCamera
extends Node3D

## Smooth Third-Person Orbit Camera with SpringArm3D collision avoidance.
## Driven by mobile touch drag on the right side of the screen or Q/E keys on PC.

@export var follow_offset: Vector3 = Vector3(0.0, 1.55, 0.0)
@export var follow_smoothing: float = 12.0
@export var touch_sensitivity: float = 0.0055
@export var keyboard_yaw_speed: float = 2.0
@export var min_pitch_deg: float = -35.0
@export var max_pitch_deg: float = 55.0
@export var default_pitch_deg: float = -16.0
@export var arm_length: float = 6.2

@onready var _spring_arm: SpringArm3D = $SpringArm3D
@onready var _camera: Camera3D = $SpringArm3D/Camera3D

var _yaw: float = 0.0
var _pitch: float = 0.0
var _target: Node3D = null

func _ready() -> void:
	_target = get_parent() as Node3D
	# Detach rotation/position inheritance so character turning doesn't spin the camera.
	top_level = true
	_pitch = deg_to_rad(default_pitch_deg)
	if _spring_arm != null:
		_spring_arm.spring_length = arm_length
		if _target is CollisionObject3D:
			_spring_arm.add_excluded_object((_target as CollisionObject3D).get_rid())
	if _target != null:
		global_position = _target.global_position + follow_offset
		_yaw = _target.rotation.y
	if _camera != null:
		_camera.current = true
	_apply_rotation()

func _physics_process(delta: float) -> void:
	if _target != null:
		var goal := _target.global_position + follow_offset
		global_position = global_position.lerp(goal, clampf(follow_smoothing * delta, 0.0, 1.0))

	var key_yaw := Input.get_axis("cam_right", "cam_left")
	if absf(key_yaw) > 0.01:
		_yaw += key_yaw * keyboard_yaw_speed * delta

	if Input.is_action_just_pressed("cam_reset") and _target != null:
		if _target.has_method("get_model_yaw"):
			reset_behind_yaw(float(_target.get_model_yaw()))
		else:
			reset_behind_yaw(_target.rotation.y)

	_apply_rotation()

func add_look_delta(delta_x: float, delta_y: float) -> void:
	_yaw -= delta_x * touch_sensitivity
	_pitch = clampf(
		_pitch - delta_y * touch_sensitivity,
		deg_to_rad(min_pitch_deg),
		deg_to_rad(max_pitch_deg)
	)
	_apply_rotation()

func reset_behind_yaw(target_yaw: float) -> void:
	_yaw = target_yaw
	_pitch = deg_to_rad(default_pitch_deg)
	_apply_rotation()

func get_yaw() -> float:
	return _yaw

func _apply_rotation() -> void:
	rotation = Vector3(_pitch, _yaw, 0.0)
