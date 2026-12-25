class_name MobileTouchControls
extends Control

## Multi-touch mobile game controls for Godot 4.3+ Android:
## - Left half: virtual analog joystick (drawn smoothly with dynamic thumb position).
## - Right half: camera drag look area (independent touch index for simultaneous move + look).
## - Action buttons: Jump, Sprint toggle, Reset Camera.
## - Compact live HUD badge: FPS, XYZ position, and player state.

signal move_vector_changed(direction: Vector2)
signal camera_drag_changed(delta_px: Vector2)
signal jump_pressed()
signal sprint_toggled(active: bool)
signal reset_camera_pressed()

@export var joystick_radius: float = 78.0
@export var knob_radius: float = 30.0
@export var deadzone: float = 0.12

@onready var _jump_btn: Button = $JumpButton
@onready var _sprint_btn: Button = $SprintButton
@onready var _reset_cam_btn: Button = $ResetCamButton
@onready var _telemetry_label: Label = $TelemetryPanel/TelemetryLabel

var _move_touch_index: int = -1
var _cam_touch_index: int = -1
var _joystick_center: Vector2 = Vector2.ZERO
var _joystick_knob: Vector2 = Vector2.ZERO
var _move_direction: Vector2 = Vector2.ZERO
var _sprinting: bool = false
var _default_joy_anchor := Vector2(150.0, -150.0)

func _ready() -> void:
	mouse_filter = Control.MOUSE_FILTER_IGNORE
	_reset_joystick_visual()
	if _jump_btn != null:
		_jump_btn.button_down.connect(_on_jump_down)
	if _sprint_btn != null:
		_sprint_btn.pressed.connect(_on_sprint_pressed)
	if _reset_cam_btn != null:
		_reset_cam_btn.pressed.connect(func(): reset_camera_pressed.emit())
	_update_sprint_visual()
	resized.connect(_reset_joystick_visual)

func update_telemetry(fps: int, pos: Vector3, speed: float, state_name: String) -> void:
	if _telemetry_label != null:
		_telemetry_label.text = "MIAMI RP 3D  |  %d FPS  |  %s  |  %.1f m/s\nX: %.1f  Y: %.1f  Z: %.1f" % [
			fps,
			state_name.to_upper(),
			speed,
			pos.x,
			pos.y,
			pos.z,
		]

func _on_jump_down() -> void:
	jump_pressed.emit()

func _on_sprint_pressed() -> void:
	_sprinting = not _sprinting
	_update_sprint_visual()
	sprint_toggled.emit(_sprinting)

func _update_sprint_visual() -> void:
	if _sprint_btn == null:
		return
	_sprint_btn.text = "جري ON" if _sprinting else "جري"
	var bg := Color(0.04, 0.72, 0.78, 0.88) if _sprinting else Color(0.08, 0.14, 0.24, 0.72)
	var style := StyleBoxFlat.new()
	style.bg_color = bg
	style.border_color = Color(0.0, 0.90, 1.0, 0.90) if _sprinting else Color(1.0, 1.0, 1.0, 0.28)
	style.set_border_width_all(2)
	style.set_corner_radius_all(20)
	_sprint_btn.add_theme_stylebox_override("normal", style)
	_sprint_btn.add_theme_stylebox_override("hover", style)
	_sprint_btn.add_theme_stylebox_override("pressed", style)

func _reset_joystick_visual() -> void:
	_joystick_center = Vector2(_default_joy_anchor.x, maxf(180.0, size.y + _default_joy_anchor.y))
	_joystick_knob = _joystick_center
	queue_redraw()

func _is_over_button(pos: Vector2) -> bool:
	for btn in [_jump_btn, _sprint_btn, _reset_cam_btn]:
		if btn != null and btn.visible and btn.get_global_rect().has_point(pos):
			return true
	return false

func _input(event: InputEvent) -> void:
	if event is InputEventScreenTouch:
		var touch := event as InputEventScreenTouch
		if touch.pressed:
			if _is_over_button(touch.position):
				return
			if touch.position.x < size.x * 0.48 and _move_touch_index == -1:
				_move_touch_index = touch.index
				_joystick_center = touch.position
				_joystick_knob = touch.position
				_move_direction = Vector2.ZERO
				queue_redraw()
			elif touch.position.x >= size.x * 0.48 and _cam_touch_index == -1:
				_cam_touch_index = touch.index
		else:
			if touch.index == _move_touch_index:
				_move_touch_index = -1
				_move_direction = Vector2.ZERO
				_reset_joystick_visual()
				move_vector_changed.emit(Vector2.ZERO)
			elif touch.index == _cam_touch_index:
				_cam_touch_index = -1
	elif event is InputEventScreenDrag:
		var drag := event as InputEventScreenDrag
		if drag.index == _move_touch_index:
			var delta := (drag.position - _joystick_center).limit_length(joystick_radius)
			_joystick_knob = _joystick_center + delta
			var norm := delta / joystick_radius
			_move_direction = Vector2.ZERO if norm.length() < deadzone else norm
			move_vector_changed.emit(_move_direction)
			queue_redraw()
		elif drag.index == _cam_touch_index:
			camera_drag_changed.emit(drag.relative)

func _draw() -> void:
	# Virtual analog joystick ring
	var base_alpha := 0.42 if _move_touch_index != -1 else 0.24
	var ring_color := Color(0.0, 0.88, 1.0, 0.85 if _move_touch_index != -1 else 0.48)
	draw_circle(_joystick_center, joystick_radius, Color(0.05, 0.11, 0.20, base_alpha))
	draw_arc(_joystick_center, joystick_radius, 0.0, TAU, 48, ring_color, 3.0, true)

	# Directional crosshair ticks
	var tick_color := Color(1.0, 1.0, 1.0, 0.25)
	draw_line(_joystick_center + Vector2(-joystick_radius * 0.5, 0), _joystick_center + Vector2(-joystick_radius * 0.25, 0), tick_color, 2.0)
	draw_line(_joystick_center + Vector2(joystick_radius * 0.25, 0), _joystick_center + Vector2(joystick_radius * 0.5, 0), tick_color, 2.0)
	draw_line(_joystick_center + Vector2(0, -joystick_radius * 0.5), _joystick_center + Vector2(0, -joystick_radius * 0.25), tick_color, 2.0)
	draw_line(_joystick_center + Vector2(0, joystick_radius * 0.25), _joystick_center + Vector2(0, joystick_radius * 0.5), tick_color, 2.0)

	# Active thumb knob
	draw_circle(_joystick_knob, knob_radius, Color(0.0, 0.84, 0.96, 0.78 if _move_touch_index != -1 else 0.50))
	draw_arc(_joystick_knob, knob_radius, 0.0, TAU, 32, Color(1.0, 1.0, 1.0, 0.88), 2.5, true)
