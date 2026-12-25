extends Node3D

## Builds procedural 3D Miami street details (road markings, crosswalks, palm trees,
## streetlamps, building windows, plaza benches, and coastal water/border) at runtime.
## Uses pure 3D primitives and StandardMaterial3D PBR materials — no external assets required.

@export var city_half_size: float = 110.0

var _mat_line_white: StandardMaterial3D
var _mat_line_yellow: StandardMaterial3D
var _mat_trunk: StandardMaterial3D
var _mat_frond: StandardMaterial3D
var _mat_pole: StandardMaterial3D
var _mat_lamp_glow: StandardMaterial3D
var _mat_window: StandardMaterial3D
var _mat_window_warm: StandardMaterial3D
var _mat_bench_wood: StandardMaterial3D
var _mat_curb: StandardMaterial3D
var _mat_roof_trim: StandardMaterial3D

func _ready() -> void:
	_init_materials()
	var props := Node3D.new()
	props.name = "GeneratedStreetDetails"
	add_child(props)

	_build_road_markings(props)
	_build_crosswalks(props)
	_build_building_windows(props)
	_build_palm_trees(props)
	_build_streetlamps(props)
	_build_plaza_benches(props)
	_build_perimeter_barriers(props)

func _init_materials() -> void:
	_mat_line_white = _make_mat(Color(0.93, 0.94, 0.96), 0.72, 0.0)
	_mat_line_yellow = _make_mat(Color(0.95, 0.77, 0.16), 0.68, 0.0)
	_mat_trunk = _make_mat(Color(0.42, 0.30, 0.20), 0.92, 0.0)
	_mat_frond = _make_mat(Color(0.14, 0.56, 0.27), 0.70, 0.0)
	_mat_pole = _make_mat(Color(0.20, 0.24, 0.30), 0.45, 0.65)
	_mat_lamp_glow = _make_mat(Color(1.0, 0.93, 0.75), 0.25, 0.0, Color(1.0, 0.86, 0.55), 1.8)
	_mat_window = _make_mat(Color(0.18, 0.48, 0.68), 0.18, 0.55, Color(0.08, 0.30, 0.45), 0.28)
	_mat_window_warm = _make_mat(Color(0.88, 0.76, 0.52), 0.22, 0.35, Color(0.95, 0.75, 0.40), 0.35)
	_mat_bench_wood = _make_mat(Color(0.56, 0.35, 0.18), 0.80, 0.0)
	_mat_curb = _make_mat(Color(0.74, 0.74, 0.72), 0.85, 0.0)
	_mat_roof_trim = _make_mat(Color(0.0, 0.86, 0.95), 0.30, 0.20, Color(0.0, 0.82, 0.95), 0.85)

func _make_mat(
	albedo: Color,
	roughness: float,
	metallic: float,
	emission: Color = Color(0, 0, 0),
	emission_energy: float = 0.0
) -> StandardMaterial3D:
	var m := StandardMaterial3D.new()
	m.albedo_color = albedo
	m.roughness = roughness
	m.metallic = metallic
	if emission_energy > 0.0:
		m.emission_enabled = true
		m.emission = emission
		m.emission_energy_multiplier = emission_energy
	return m

func _add_box(
	parent: Node3D,
	box_size: Vector3,
	pos: Vector3,
	mat: Material,
	rot_deg: Vector3 = Vector3.ZERO
) -> MeshInstance3D:
	var mi := MeshInstance3D.new()
	var mesh := BoxMesh.new()
	mesh.size = box_size
	mi.mesh = mesh
	mi.material_override = mat
	mi.position = pos
	mi.rotation_degrees = rot_deg
	parent.add_child(mi)
	return mi

func _build_road_markings(parent: Node3D) -> void:
	# Centerline dashes along main avenues (x=0, z=0) skipping central plaza
	for d in range(-98, 100, 8):
		if abs(d) < 22:
			continue
		# North-South avenue center dashes
		_add_box(parent, Vector3(0.28, 0.02, 4.0), Vector3(0.0, 0.035, float(d)), _mat_line_yellow)
		# East-West avenue center dashes
		_add_box(parent, Vector3(4.0, 0.02, 0.28), Vector3(float(d), 0.035, 0.0), _mat_line_yellow)

	# Secondary loop road dashes at +/- 58m
	for offset in [-58.0, 58.0]:
		for d in range(-54, 56, 8):
			if abs(d) < 12:
				continue
			_add_box(parent, Vector3(0.22, 0.02, 3.6), Vector3(offset, 0.035, float(d)), _mat_line_white)
			_add_box(parent, Vector3(3.6, 0.02, 0.22), Vector3(float(d), 0.035, offset), _mat_line_white)

func _build_crosswalks(parent: Node3D) -> void:
	var stripe_offsets := [-5.4, -3.6, -1.8, 0.0, 1.8, 3.6, 5.4]
	for s in stripe_offsets:
		# Around central plaza edges
		_add_box(parent, Vector3(0.9, 0.02, 3.2), Vector3(s, 0.036, 20.0), _mat_line_white)
		_add_box(parent, Vector3(0.9, 0.02, 3.2), Vector3(s, 0.036, -20.0), _mat_line_white)
		_add_box(parent, Vector3(3.2, 0.02, 0.9), Vector3(20.0, 0.036, s), _mat_line_white)
		_add_box(parent, Vector3(3.2, 0.02, 0.9), Vector3(-20.0, 0.036, s), _mat_line_white)

func _build_building_windows(parent: Node3D) -> void:
	var buildings := get_node_or_null("Buildings")
	if buildings == null:
		return

	var idx := 0
	for child in buildings.get_children():
		if not (child is StaticBody3D):
			continue
		var col := child.get_node_or_null("CollisionShape3D") as CollisionShape3D
		if col == null or not (col.shape is BoxShape3D):
			continue
		var sz := (col.shape as BoxShape3D).size
		var cpos := child.position
		var win_mat := _mat_window if idx % 2 == 0 else _mat_window_warm
		idx += 1

		# Glowing Art Deco neon roof trim
		_add_box(
			parent,
			Vector3(sz.x + 0.35, 0.45, sz.z + 0.35),
			Vector3(cpos.x, cpos.y + sz.y * 0.5 - 0.35, cpos.z),
			_mat_roof_trim
		)

		# Horizontal window bands on all four facades
		var floors := int(clamp(floor(sz.y / 4.2), 2.0, 10.0))
		for f in range(1, floors):
			var fy := (cpos.y - sz.y * 0.5) + float(f) * 4.0
			if fy > cpos.y + sz.y * 0.5 - 2.2:
				continue
			# Front/back bands
			_add_box(parent, Vector3(sz.x - 1.6, 1.5, 0.18), Vector3(cpos.x, fy, cpos.z + sz.z * 0.5 + 0.04), win_mat)
			_add_box(parent, Vector3(sz.x - 1.6, 1.5, 0.18), Vector3(cpos.x, fy, cpos.z - sz.z * 0.5 - 0.04), win_mat)
			# Left/right bands
			_add_box(parent, Vector3(0.18, 1.5, sz.z - 1.6), Vector3(cpos.x + sz.x * 0.5 + 0.04, fy, cpos.z), win_mat)
			_add_box(parent, Vector3(0.18, 1.5, sz.z - 1.6), Vector3(cpos.x - sz.x * 0.5 - 0.04, fy, cpos.z), win_mat)

func _build_palm_trees(parent: Node3D) -> void:
	var positions := [
		Vector3(14.5, 0.0, 14.5), Vector3(-14.5, 0.0, 14.5),
		Vector3(14.5, 0.0, -14.5), Vector3(-14.5, 0.0, -14.5),
		Vector3(11.0, 0.0, 32.0), Vector3(-11.0, 0.0, 32.0),
		Vector3(11.0, 0.0, -32.0), Vector3(-11.0, 0.0, -32.0),
		Vector3(32.0, 0.0, 11.0), Vector3(-32.0, 0.0, 11.0),
		Vector3(32.0, 0.0, -11.0), Vector3(-32.0, 0.0, -11.0),
		Vector3(11.0, 0.0, 74.0), Vector3(-11.0, 0.0, 74.0),
		Vector3(74.0, 0.0, 11.0), Vector3(-74.0, 0.0, -11.0),
	]
	for p in positions:
		_spawn_palm(parent, p)

func _spawn_palm(parent: Node3D, base_pos: Vector3) -> void:
	var tree := Node3D.new()
	tree.position = base_pos
	parent.add_child(tree)

	# Segmented gently curved trunk
	var trunk_height := 6.6
	var trunk_mesh := CylinderMesh.new()
	trunk_mesh.top_radius = 0.22
	trunk_mesh.bottom_radius = 0.36
	trunk_mesh.height = trunk_height
	trunk_mesh.radial_segments = 8
	var trunk := MeshInstance3D.new()
	trunk.mesh = trunk_mesh
	trunk.material_override = _mat_trunk
	trunk.position = Vector3(0.0, trunk_height * 0.5, 0.0)
	trunk.rotation_degrees = Vector3(0.0, 0.0, 3.5)
	tree.add_child(trunk)

	# 6 fanned palm fronds
	var crown := Node3D.new()
	crown.position = Vector3(-0.2, trunk_height, 0.0)
	tree.add_child(crown)
	for i in range(6):
		var angle := float(i) * 60.0
		var pivot := Node3D.new()
		pivot.rotation_degrees = Vector3(0.0, angle, 0.0)
		crown.add_child(pivot)
		_add_box(pivot, Vector3(0.72, 0.10, 3.2), Vector3(0.0, 0.0, 1.55), _mat_frond, Vector3(22.0, 0.0, 0.0))

func _build_streetlamps(parent: Node3D) -> void:
	var positions := [
		Vector3(9.5, 0.0, 26.0), Vector3(-9.5, 0.0, 26.0),
		Vector3(9.5, 0.0, -26.0), Vector3(-9.5, 0.0, -26.0),
		Vector3(26.0, 0.0, 9.5), Vector3(26.0, 0.0, -9.5),
		Vector3(-26.0, 0.0, 9.5), Vector3(-26.0, 0.0, -9.5),
		Vector3(9.5, 0.0, 48.0), Vector3(-9.5, 0.0, 48.0),
		Vector3(9.5, 0.0, -48.0), Vector3(-9.5, 0.0, -48.0),
		Vector3(48.0, 0.0, 9.5), Vector3(-48.0, 0.0, 9.5),
	]
	for p in positions:
		var lamp := Node3D.new()
		lamp.position = p
		parent.add_child(lamp)
		_add_box(lamp, Vector3(0.18, 5.2, 0.18), Vector3(0.0, 2.6, 0.0), _mat_pole)
		_add_box(lamp, Vector3(1.1, 0.14, 0.18), Vector3(0.45 if p.x < 0.0 else -0.45, 5.15, 0.0), _mat_pole)
		var bulb_x := 0.88 if p.x < 0.0 else -0.88
		_add_box(lamp, Vector3(0.46, 0.22, 0.34), Vector3(bulb_x, 5.02, 0.0), _mat_lamp_glow)

func _build_plaza_benches(parent: Node3D) -> void:
	var benches := [
		[Vector3(6.5, 0.0, 7.5), 0.0],
		[Vector3(-6.5, 0.0, 7.5), 0.0],
		[Vector3(6.5, 0.0, -7.5), 180.0],
		[Vector3(-6.5, 0.0, -7.5), 180.0],
	]
	for entry in benches:
		var b := Node3D.new()
		b.position = entry[0]
		b.rotation_degrees = Vector3(0.0, entry[1], 0.0)
		parent.add_child(b)
		_add_box(b, Vector3(2.2, 0.14, 0.6), Vector3(0.0, 0.52, 0.0), _mat_bench_wood)
		_add_box(b, Vector3(2.2, 0.55, 0.12), Vector3(0.0, 0.82, -0.24), _mat_bench_wood)
		_add_box(b, Vector3(0.16, 0.48, 0.5), Vector3(-0.85, 0.24, 0.0), _mat_pole)
		_add_box(b, Vector3(0.16, 0.48, 0.5), Vector3(0.85, 0.24, 0.0), _mat_pole)

func _build_perimeter_barriers(parent: Node3D) -> void:
	# Invisible + visual low coastal curb keeping player on the test city island
	var sides := [
		[Vector3(city_half_size * 2.0, 1.0, 1.2), Vector3(0.0, 0.5, city_half_size)],
		[Vector3(city_half_size * 2.0, 1.0, 1.2), Vector3(0.0, 0.5, -city_half_size)],
		[Vector3(1.2, 1.0, city_half_size * 2.0), Vector3(city_half_size, 0.5, 0.0)],
		[Vector3(1.2, 1.0, city_half_size * 2.0), Vector3(-city_half_size, 0.5, 0.0)],
	]
	for s in sides:
		var body := StaticBody3D.new()
		body.position = s[1]
		var col := CollisionShape3D.new()
		var shape := BoxShape3D.new()
		shape.size = s[0]
		col.shape = shape
		body.add_child(col)
		parent.add_child(body)
		_add_box(body, s[0], Vector3.ZERO, _mat_curb)
