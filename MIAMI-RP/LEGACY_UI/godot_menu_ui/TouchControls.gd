extends Control

## Customizable Android touch controls (Phase 2 foundation for Phase 3 PlayerController).
## Emits normalized movement Vector2 and discrete action signals.

signal move_vector_changed(direction: Vector2)
signal jump_pressed()
signal sprint_toggled(active: bool)
signal interact_pressed()

@export var joystick_radius: float = 72.0
@export var deadzone: float = 0.12

var _touch_index: int = -1
var _origin: Vector2 = Vector2.ZERO
var _direction: Vector2 = Vector2.ZERO
var _sprinting: bool = false

func get_move_vector() -> Vector2:
	return _direction

func toggle_sprint() -> void:
	_sprinting = not _sprinting
	sprint_toggled.emit(_sprinting)

func trigger_jump() -> void:
	jump_pressed.emit()

func trigger_interact() -> void:
	interact_pressed.emit()

func _input(event: InputEvent) -> void:
	if event is InputEventScreenTouch:
		var touch := event as InputEventScreenTouch
		var left_half := size.x * 0.5
		if touch.pressed and _touch_index == -1 and touch.position.x < left_half:
			_touch_index = touch.index
			_origin = touch.position
			_direction = Vector2.ZERO
		elif not touch.pressed and touch.index == _touch_index:
			_touch_index = -1
			_direction = Vector2.ZERO
			move_vector_changed.emit(_direction)
	elif event is InputEventScreenDrag and event.index == _touch_index:
		var drag := event as InputEventScreenDrag
		var delta := drag.position - _origin
		var clamped := delta.limit_length(joystick_radius)
		var norm := clamped / joystick_radius
		_direction = Vector2.ZERO if norm.length() < deadzone else norm
		move_vector_changed.emit(_direction)
