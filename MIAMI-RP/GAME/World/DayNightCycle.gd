class_name DayNightCycle
extends Node

## Mobile-friendly day/night lighting and weather controller (Godot 4.3+).
## Adjusts DirectionalLight3D rotation/energy and WorldEnvironment fog without heavy shaders.

signal weather_changed(weather_state: String)

enum WeatherState { CLEAR, FOG, RAIN }

@export var sun_light_path: NodePath
@export var world_env_path: NodePath
@export var day_duration_seconds: float = 900.0 # 15 real minutes = 24 in-game hours
@export_range(0.0, 24.0) var time_of_day_hours: float = 10.0

var current_weather: WeatherState = WeatherState.CLEAR
var _sun: DirectionalLight3D
var _env: Environment

func _ready() -> void:
	if not sun_light_path.is_empty():
		_sun = get_node_or_null(sun_light_path) as DirectionalLight3D
	if not world_env_path.is_empty():
		var we := get_node_or_null(world_env_path) as WorldEnvironment
		if we != null:
			_env = we.environment
	_apply_lighting()

func _process(delta: float) -> void:
	if day_duration_seconds > 1.0:
		time_of_day_hours = fmod(time_of_day_hours + (delta / day_duration_seconds) * 24.0, 24.0)
	_apply_lighting()

func set_weather(state_name: String) -> void:
	match state_name.to_lower():
		"rain":
			current_weather = WeatherState.RAIN
		"fog":
			current_weather = WeatherState.FOG
		_:
			current_weather = WeatherState.CLEAR
	_apply_lighting()
	weather_changed.emit(get_weather_name())

func get_weather_name() -> String:
	match current_weather:
		WeatherState.RAIN:
			return "rain"
		WeatherState.FOG:
			return "fog"
		_:
			return "clear"

func _apply_lighting() -> void:
	var day_frac := time_of_day_hours / 24.0
	var sun_angle_deg := (day_frac - 0.25) * 360.0
	var elevation := sin(deg_to_rad(sun_angle_deg))

	if _sun != null:
		_sun.rotation_degrees.x = -clamp(sun_angle_deg, -10.0, 190.0)
		var base_energy := clamp(elevation * 1.4, 0.08, 1.25)
		if current_weather == WeatherState.RAIN:
			base_energy *= 0.65
		elif current_weather == WeatherState.FOG:
			base_energy *= 0.75
		_sun.light_energy = base_energy

		if elevation > 0.25:
			_sun.light_color = Color(1.0, 0.96, 0.9)
		elif elevation > 0.0:
			_sun.light_color = Color(1.0, 0.65, 0.42) # Miami sunset tint
		else:
			_sun.light_color = Color(0.35, 0.45, 0.72) # Moonlight

	if _env != null:
		_env.fog_enabled = (current_weather != WeatherState.CLEAR) or (elevation < 0.05)
		match current_weather:
			WeatherState.RAIN:
				_env.fog_density = 0.008
			WeatherState.FOG:
				_env.fog_density = 0.015
			_:
				_env.fog_density = 0.002 if elevation < 0.05 else 0.0
