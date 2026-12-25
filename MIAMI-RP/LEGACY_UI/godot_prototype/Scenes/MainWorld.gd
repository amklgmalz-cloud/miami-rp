extends Node3D

## Root wiring script for the standalone playable 3D prototype (MainWorld.tscn).
## Connects MobileTouchControls signals directly to PlayerController and updates telemetry.

@onready var _player: PlayerController = $Player
@onready var _touch_controls: MobileTouchControls = $HudLayer/MobileTouchControls

var _telemetry_timer: float = 0.0

func _ready() -> void:
	if _player == null or _touch_controls == null:
		return
	_touch_controls.move_vector_changed.connect(_player.set_move_input)
	_touch_controls.camera_drag_changed.connect(_player.add_camera_look)
	_touch_controls.jump_pressed.connect(_player.request_jump)
	_touch_controls.sprint_toggled.connect(_player.set_sprint)
	_touch_controls.reset_camera_pressed.connect(_player.reset_camera)
	_refresh_telemetry()

func _process(delta: float) -> void:
	_telemetry_timer += delta
	if _telemetry_timer >= 0.12:
		_telemetry_timer = 0.0
		_refresh_telemetry()

func _refresh_telemetry() -> void:
	if _player == null or _touch_controls == null:
		return
	_touch_controls.update_telemetry(
		int(Engine.get_frames_per_second()),
		_player.global_position,
		_player.get_horizontal_speed(),
		_player.get_state_name()
	)
