class_name ChunkStreamer
extends Node3D

## Lightweight chunk streaming manager for the 10 Miami RP districts (Godot 4.3+ Mobile).
## Loads district blockout chunks within load_radius_chunks and hides/frees distant ones.

signal district_changed(new_district: String)
signal chunk_loaded(chunk_key: Vector2i, district: String)
signal chunk_unloaded(chunk_key: Vector2i)

@export var target_path: NodePath
@export var load_radius_chunks: int = 2
@export var chunk_size_meters: float = 128.0
@export var check_interval_seconds: float = 0.5

## Approximate world centers for all 10 Miami RP districts (in meters, XZ plane).
const DISTRICT_CENTERS: Dictionary = {
	"downtown": Vector2(0.0, 0.0),
	"residential": Vector2(-150.0, 100.0),
	"industrial": Vector2(-200.0, -100.0),
	"commercial": Vector2(120.0, 40.0),
	"beach": Vector2(260.0, 150.0),
	"airport": Vector2(-260.0, 200.0),
	"port": Vector2(160.0, -210.0),
	"government": Vector2(-40.0, 160.0),
	"police": Vector2(-120.0, -140.0),
	"medical": Vector2(180.0, -120.0),
}

var _target: Node3D
var _loaded_chunks: Dictionary = {}
var _current_district: String = "downtown"
var _timer: float = 0.0

func _ready() -> void:
	if not target_path.is_empty():
		_target = get_node_or_null(target_path) as Node3D

func _process(delta: float) -> void:
	if _target == null:
		return
	_timer += delta
	if _timer < check_interval_seconds:
		return
	_timer = 0.0
	_update_streaming(_target.global_position)

func resolve_district(world_pos: Vector3) -> String:
	var p := Vector2(world_pos.x, world_pos.z)
	var best_name := "downtown"
	var best_dist_sq := INF
	for district_name in DISTRICT_CENTERS.keys():
		var center: Vector2 = DISTRICT_CENTERS[district_name]
		var d_sq := p.distance_squared_to(center)
		if d_sq < best_dist_sq:
			best_dist_sq = d_sq
			best_name = String(district_name)
	return best_name

func _pos_to_chunk(world_pos: Vector3) -> Vector2i:
	return Vector2i(
		int(floor(world_pos.x / chunk_size_meters)),
		int(floor(world_pos.z / chunk_size_meters))
	)

func _update_streaming(world_pos: Vector3) -> void:
	var center := _pos_to_chunk(world_pos)
	var desired: Dictionary = {}

	for dx in range(-load_radius_chunks, load_radius_chunks + 1):
		for dz in range(-load_radius_chunks, load_radius_chunks + 1):
			var key := Vector2i(center.x + dx, center.y + dz)
			desired[key] = true
			if not _loaded_chunks.has(key):
				var chunk_world := Vector3(
					(float(key.x) + 0.5) * chunk_size_meters,
					0.0,
					(float(key.y) + 0.5) * chunk_size_meters
				)
				var district := resolve_district(chunk_world)
				var node := Node3D.new()
				node.name = "Chunk_%d_%d_%s" % [key.x, key.y, district]
				node.position = Vector3(float(key.x) * chunk_size_meters, 0.0, float(key.y) * chunk_size_meters)
				add_child(node)
				_loaded_chunks[key] = {"node": node, "district": district}
				chunk_loaded.emit(key, district)

	var to_remove: Array[Vector2i] = []
	for key in _loaded_chunks.keys():
		if not desired.has(key):
			to_remove.append(key)

	for key in to_remove:
		var entry: Dictionary = _loaded_chunks[key]
		var node: Node3D = entry["node"]
		if is_instance_valid(node):
			node.queue_free()
		_loaded_chunks.erase(key)
		chunk_unloaded.emit(key)

	var nearest := resolve_district(world_pos)
	if nearest != _current_district:
		_current_district = nearest
		district_changed.emit(nearest)

func get_current_district() -> String:
	return _current_district

func get_loaded_chunk_count() -> int:
	return _loaded_chunks.size()
