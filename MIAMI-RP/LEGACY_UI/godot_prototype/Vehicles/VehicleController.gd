extends VehicleBody3D

## Starter 3D vehicle controller for MIAMI RP MOBILE.
## Blocks throttle when fuel reaches 0; fuel state is synced with MIAMI-RP/SERVER.

signal fuel_changed(new_fuel: float)

@export var max_engine_force: float = 360.0
@export var max_brake_force: float = 18.0
@export var max_steer_angle: float = 0.45
@export var fuel_burn_per_second: float = 0.35

var vehicle_id: int = -1
var fuel: float = 100.0
var is_driver_active: bool = false
var throttle_input: float = 0.0
var steer_input: float = 0.0
var braking: bool = false

func set_driving_inputs(throttle: float, steer: float, brake_active: bool) -> void:
	throttle_input = clampf(throttle, -1.0, 1.0)
	steer_input = clampf(steer, -1.0, 1.0)
	braking = brake_active

func _physics_process(delta: float) -> void:
	if not is_driver_active:
		engine_force = 0.0
		brake = 6.0
		return

	if fuel <= 0.0:
		engine_force = 0.0
		brake = max_brake_force if braking else 4.0
		return

	engine_force = throttle_input * max_engine_force
	brake = max_brake_force if braking else 0.0
	steering = move_toward(steering, steer_input * max_steer_angle, delta * 2.5)

	if absf(throttle_input) > 0.05:
		fuel = maxf(0.0, fuel - fuel_burn_per_second * absf(throttle_input) * delta)
		fuel_changed.emit(fuel)
