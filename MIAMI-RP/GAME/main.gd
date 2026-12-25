extends Node3D

const PORT = 7777
# اكتب هنا IP السيرفر عشان اللاعبين ميكتبوش حاجة
const SERVER_IP = ""
# أسماء الأدمن على السيرفر (لازم تسجلها أول واحد عشان محدش ياخدها)
const ADMINS = []
const SAVE = "user://save.json"
const JAIL = Vector3(20, 1.1, 20)
const RULES = "القوانين: ممنوع الشتيمة - ممنوع تأذي لاعب بدون سبب - التزم بدورك - ممنوع الغش"
const JOBS = {"delivery": "دليفري", "taxi": "تاكسي", "police": "شرطي", "doctor": "دكتور", "fire": "إطفائي", "trash": "عامل نظافة", "teacher": "مدرس", "engineer": "مهندس", "chef": "طباخ", "farmer": "فلاح", "mechanic": "ميكانيكي", "plumber": "سباك", "electric": "كهربائي", "carpenter": "نجار", "painter": "نقاش", "postman": "ساعي بريد", "pilot": "طيار", "reporter": "صحفي", "guard": "أمن", "barber": "حلاق"}
const PAY = {"delivery": 50, "taxi": 80, "doctor": 100, "fire": 90, "trash": 40, "teacher": 70, "engineer": 110, "chef": 75, "farmer": 55, "mechanic": 85, "plumber": 80, "electric": 85, "carpenter": 70, "painter": 60, "postman": 55, "pilot": 150, "reporter": 90, "guard": 65, "barber": 60}
# الاسم، السعر، السرعة أو الشبع، اللون
const CARS = [["فيات", 300, 16, Color.CRIMSON], ["ملاكي", 900, 20, Color.ROYAL_BLUE], ["جيب", 2000, 24, Color.DARK_OLIVE_GREEN], ["سبور", 4000, 29, Color.ORANGE_RED], ["سوبر", 9000, 36, Color.GOLD]]
const PETS = [["قطة", 250, 0.6, Color.ORANGE], ["كلب", 400, 1.0, Color.SIENNA], ["خروف", 700, 1.1, Color.WHITE_SMOKE], ["حصان", 2500, 1.7, Color.SADDLE_BROWN], ["دب", 6000, 1.9, Color.DIM_GRAY]]
const HATS = [["كاب", 100, 0, Color.RED], ["طربوش", 200, 1, Color.DARK_RED], ["خوذة", 350, 2, Color.YELLOW], ["برنيطة", 600, 3, Color.BLACK], ["تاج", 5000, 4, Color.GOLD]]
const FOODS = [["عيش", 5, 15], ["فول", 10, 30], ["طعمية", 15, 45], ["كشري", 25, 80], ["مشويات", 60, 100]]
const VERSION = 24
# حط هنا رابط ملف التحديث: {"version": 12, "link": "رابط الـ APK"}
const UPDATE_URL = "https://miami-rp.amklgmalz.workers.dev/api/v1/game-update"
const GANGS = [["مدني", Color.WHITE_SMOKE], ["عصابة البحر", Color.DEEP_SKY_BLUE], ["عصابة النخيل", Color.LIME_GREEN], ["عصابة الغروب", Color.HOT_PINK], ["الشرطة", Color.ROYAL_BLUE], ["الإسعاف", Color.RED]]
const RANKS = ["جديد", "عضو", "نائب", "قائد"]
const ATMS = [Vector3(-5.5, 0, 12), Vector3(34, 0, -5.5), Vector3(-45.5, 0, -34)]
const BIZ = [["كافيه", 2000, 60], ["محل لبس", 4000, 130], ["معرض عربيات", 8000, 280], ["فندق", 15000, 550]]
const BIZ_AT = [Vector3(51, 0, 11), Vector3(69, 0, 11), Vector3(51, 0, 29), Vector3(69, 0, 29)]
const HOUSE_AT = [Vector3(-69, 0, 11), Vector3(-51, 0, 11), Vector3(-69, 0, 29), Vector3(-51, 0, 29)]
const HOUSE_PRICE = 3000
const PARKED = [Vector3(5.8, 1.1, 10), Vector3(-5.8, 1.1, -10), Vector3(34, 1.1, 5.8), Vector3(-34, 1.1, -5.8), Vector3(45.8, 1.1, 30)]
const ACTIONS = ["بيسلّم على الناس", "بيطلّع بطاقته", "رافع إيده ومستسلم", "بينادي الإسعاف", "بيطلب الشرطة", "بيعزم الناس على أكل"]
const STATION = Vector3(32, 0, 14)
const RACE = [Vector3(40, 0.5, 0), Vector3(40, 0.5, 80), Vector3(-80, 0.5, 80), Vector3(-80, 0.5, -80), Vector3(80, 0.5, -80), Vector3(0, 0.5, 0)]
const ROADS = [-160, -120, -80, -40, 0, 40, 80, 120, 160]

# عند صاحب السيرفر فقط
var data = {}
var bans = []
var last_chat = {}

# عند كل لاعب
var roster = {}
var avatars = {}
var my_name = ""
var me: CharacterBody3D
var camera: Camera3D
var target_mark: MeshInstance3D
var finger = -1
var start = Vector2.ZERO
var move = Vector2.ZERO
var jailed = 0.0
var menu: Control
var hud: Control
var name_edit: LineEdit
var ip_edit: LineEdit
var menu_msg: Label
var info: Label
var log_box: Label
var chat_edit: LineEdit
var lines = []
var sun: DirectionalLight3D
var sky: Environment
var riding = false
var facing = 0.0
var my_person: Node3D
var my_car: Node3D
var hunger_time = 0.0
var minimap: Control
var stick: Control
var cam_yaw = 0.0
var cam_pitch = 0.28
var look_finger = -1
var building_models = []
var car_models = []
var pass_edit: LineEdit
var my_pass = ""
var fuel = 100.0
var food_bar: ProgressBar
var fuel_bar: ProgressBar
var money_label: Label
var gang_panel: Control
var action_panel: Control
var admin_panel: Control
var bank_panel: Control
var phone_panel: Control
var biz = {}
var houses = {}
var biz_labels = []
var house_labels = []
var door_shapes = []
var door_meshes = []
var parked_cars = []
var car_speed = 0.0
var health_bar: ProgressBar
var armor_bar: ProgressBar
var clock_label: Label
var speed_label: Label
var ping_at = Vector3.ZERO
var ping_time = 0.0
var pay_time = 0.0
var crash_wait = 0.0
var attack = 0
var needs_label: Label
var grain: NoiseTexture2D
var sky_paint: ProceduralSkyMaterial
var sky_step = -1
var running = false
var net_time = 0.0
var ferris: Node3D
var ball_node: MeshInstance3D
var ball_speed = Vector3.ZERO
var ball_wait = 0.0
var ride_time = 0.0
var dedicated = false
var sensitivity = 1.0
var low_graphics = false
var attack_time = 0.0
var big_map: Control
var edge_mat: StandardMaterial3D
var cam_far = false
var walkers = []
var shirt = 0
var dancing = false
var jobs_panel: Control
var shop_panel: Control
var target_prop: Node3D
var chest: Node3D
var treasure = null
var treasure_time = 0.0
var my_dog: Node3D
var rain: CPUParticles3D
var coin_sound: AudioStreamPlayer
var horn_sound: AudioStreamPlayer
var lamp_mat = StandardMaterial3D.new()
const SHIRTS = [Color.WHITE_SMOKE, Color.RED, Color.BLUE, Color.BLACK, Color.GOLD, Color.HOT_PINK, Color.LIME_GREEN]
var traffic = []

func _ready():
	build_world()
	build_ui()
	check_update()
	ip_edit.text = SERVER_IP
	if OS.has_feature("dedicated_server") or "--server" in OS.get_cmdline_user_args():
		start_dedicated()
	build_life()
	multiplayer.connected_to_server.connect(func(): join.rpc_id(1, my_name, VERSION, my_pass))
	multiplayer.connection_failed.connect(func(): leave("فشل الاتصال. راجع العنوان والواي فاي"))
	multiplayer.server_disconnected.connect(func(): leave("انقطع الاتصال بالسيرفر"))
	multiplayer.peer_disconnected.connect(on_left)

# ---------- العالم ----------

func build_world():
	sun = DirectionalLight3D.new()
	sun.rotation_degrees = Vector3(-50, 30, 0)
	add_child(sun)
	var env = WorldEnvironment.new()
	env.environment = Environment.new()
	env.environment.background_mode = Environment.BG_COLOR
	env.environment.background_color = Color.SKY_BLUE
	env.environment.ambient_light_source = Environment.AMBIENT_SOURCE_COLOR
	env.environment.ambient_light_color = Color(0.5, 0.5, 0.5)
	add_child(env)
	sky = env.environment
	sky.tonemap_mode = Environment.TONE_MAPPER_ACES
	sky_paint = ProceduralSkyMaterial.new()
	var dome = Sky.new()
	dome.sky_material = sky_paint
	sky.sky = dome
	sky.background_mode = Environment.BG_SKY
	sky.fog_enabled = true
	sky.fog_density = 0.002
	sun.shadow_enabled = true
	sun.shadow_blur = 1.5
	sun.light_color = Color(1.0, 0.95, 0.85)
	sun.directional_shadow_max_distance = 60.0
	building_models = load_pack("buildings")
	car_models = load_pack("cars")
	make_box(Vector3(0, -0.5, 0), Vector3(400, 1, 400), Color(0.33, 0.45, 0.28))
	for r in ROADS:
		add_part(self, Vector3(r, 0.01, 0), Vector3(8, 0.02, 400), Color(0.22, 0.23, 0.26))
		for side in [-4.8, 4.8]:
			add_part(self, Vector3(r + side, 0.005, 0), Vector3(1.6, 0.02, 400), Color(0.65, 0.63, 0.6))
			add_part(self, Vector3(0, 0.008, r + side), Vector3(400, 0.02, 1.6), Color(0.65, 0.63, 0.6))
		add_part(self, Vector3(0, 0.02, r), Vector3(400, 0.02, 8), Color(0.22, 0.23, 0.26))
		for d in range(-195, 196, 10):
			add_part(self, Vector3(r, 0.04, d), Vector3(0.3, 0.02, 3), Color.WHITE)
			add_part(self, Vector3(d, 0.04, r), Vector3(3, 0.02, 0.3), Color.WHITE)
	for edge in [-200, 200]:
		make_box(Vector3(edge, 2, 0), Vector3(2, 4, 400), Color.GRAY)
		make_box(Vector3(0, 2, edge), Vector3(400, 4, 2), Color.GRAY)
	var first = get_child_count()
	build_districts()
	# المباني البعيدة متترسمش عشان الموبايل
	for i in range(first, get_child_count()):
		limit_view(get_child(i))
	build_home()
	build_lamps()
	build_room(Vector3(30, 0, -30), Color.WHITE, "المستشفى", Color.RED)
	build_room(Vector3(30, 0, -12), Color.SKY_BLUE, "قسم الشرطة", Color.NAVY_BLUE)
	build_room(Vector3(-30, 0, 30), Color.KHAKI, "السوبر ماركت", Color.DARK_GREEN)
	build_extras()
	build_station()
	build_city_extras()
	build_landmarks()
	target_prop = Node3D.new()
	add_child(target_prop)
	chest = Node3D.new()
	add_part(chest, Vector3(0, 0.5, 0), Vector3(1.4, 0.9, 1), Color.SADDLE_BROWN)
	add_part(chest, Vector3(0, 1.05, 0), Vector3(1.5, 0.25, 1.1), Color.GOLD)
	add_label(chest, "الكنز 300", Vector3(0, 3, 0))
	chest.visible = false
	add_child(chest)
	add_label(self, "مقلب الزبالة", Vector3(-30, 3, -30))
	var spots = [Vector3(-10, 0, -28), Vector3(10, 0, -28), Vector3(-10, 0, -14), Vector3(10, 0, -14), Vector3(-10, 0, 14), Vector3(10, 0, 14), Vector3(-22, 0, -28), Vector3(22, 0, -28), Vector3(-22, 0, -14), Vector3(22, 0, -14), Vector3(-22, 0, 14), Vector3(-10, 0, 28), Vector3(10, 0, 28)]
	for n in spots.size():
		add_collision(building_models[n % building_models.size()], spots[n], 6.5)
	add_label(self, "المطعم", Vector3(-10, 8, 28))
	for z in [-35, -21, -7, 7, 21, 35]:
		for x in [-5.5, 5.5]:
			build_palm(Vector3(x, 0, z))
	make_box(Vector3(24, 0.03, 20), Vector3(1, 3, 6), Color.BLACK)
	add_label(self, "السجن", Vector3(20, 3, 20))
	camera = Camera3D.new()
	camera.position = Vector3(0, 14, 22)
	camera.rotation_degrees = Vector3(-30, 0, 0)
	add_child(camera)
	target_mark = make_mesh(CylinderMesh.new(), Color.YELLOW)
	target_mark.scale = Vector3(2, 6, 2)
	target_mark.visible = false
	add_child(target_mark)

# نفس الرقم العشوائي عشان المدينة تبقى واحدة عند كل اللاعبين
func build_districts():
	var rng = RandomNumberGenerator.new()
	rng.seed = 12345
	var paints = [Color.PINK, Color.AQUAMARINE, Color.PEACH_PUFF, Color.LIGHT_SKY_BLUE, Color.PLUM, Color.LEMON_CHIFFON, Color.CORAL, Color.WHITE_SMOKE]
	var centers = [-180, -140, -100, -60, -20, 20, 60, 100, 140, 180]
	for cx in centers:
		for cz in centers:
			if abs(cx) == 20 and abs(cz) == 20:
				continue
			if (abs(cx) in [60, 100] and cz == 20) or (cx == 20 and cz == 100):
				continue
			if rng.randf() < 0.18:
				build_park(Vector3(cx, 0, cz), rng)
				continue
			for dx in [-8, 8]:
				for dz in [-8, 8]:
					var height = rng.randi_range(4, 14)
					var at = Vector3(cx + dx, height / 2.0, cz + dz)
					var pick_number = rng.randi()
					if building_models.is_empty():
						build_tower(at, height, paints[pick_number % paints.size()])
					else:
						var scene = building_models[pick_number % building_models.size()]
						add_collision(scene, Vector3(cx + dx, 0, cz + dz), 10.0)

func build_home():
	add_part(self, Vector3(30, 0.06, 30), Vector3(9, 0.05, 9), Color.PERU)
	make_box(Vector3(30, 1.25, 34.5), Vector3(9, 2.5, 0.3), Color.BEIGE)
	make_box(Vector3(25.5, 1.25, 30), Vector3(0.3, 2.5, 9), Color.BEIGE)
	make_box(Vector3(34.5, 1.25, 30), Vector3(0.3, 2.5, 9), Color.BEIGE)
	make_box(Vector3(27, 1.25, 25.5), Vector3(3, 2.5, 0.3), Color.BEIGE)
	make_box(Vector3(33, 1.25, 25.5), Vector3(3, 2.5, 0.3), Color.BEIGE)
	# سرير
	make_box(Vector3(27, 0.3, 32.8), Vector3(2, 0.6, 3), Color.ROYAL_BLUE)
	add_part(self, Vector3(27, 0.7, 33.8), Vector3(1.6, 0.25, 0.8), Color.WHITE)
	# كنبة وتلفزيون
	make_box(Vector3(33.6, 0.4, 29), Vector3(1, 0.8, 3), Color.FIREBRICK)
	add_part(self, Vector3(30.8, 0.4, 29), Vector3(0.6, 0.8, 2), Color.SADDLE_BROWN)
	add_part(self, Vector3(30.8, 1.3, 29), Vector3(0.15, 1, 1.8), Color.BLACK)
	# تلاجة
	make_box(Vector3(33.5, 1, 33.5), Vector3(1.2, 2, 1.2), Color.WHITE_SMOKE)
	add_label(self, "البيت", Vector3(30, 4, 30))

func build_lamps():
	for r in ROADS:
		for d in range(-190, 191, 20):
			if d in ROADS:
				continue
			for at in [Vector3(r + 4.3, 0, d), Vector3(d, 0, r + 4.3)]:
				var first = get_child_count()
				var post = fit_model(load("res://models/props/streetlight.gltf"), 1.3)
				post.position = at
				if at.x != r + 4.3:
					post.rotation.y = -PI / 2
				add_child(post)
				var arm = Vector3(-0.55, 0, 0).rotated(Vector3.UP, post.rotation.y)
				var bulb = add_part(self, at + arm + Vector3(0, post.get_meta("height") - 0.2, 0), Vector3(0.3, 0.1, 0.3), Color.GRAY)
				bulb.material_override = lamp_mat
				for i in range(first, get_child_count()):
					limit_view(get_child(i))

func paint_shirt(person, index):
	var color = SHIRTS[index % SHIRTS.size()]
	person.get_child(2).get_child(0).material_override.albedo_color = color
	person.get_child(3).get_child(0).material_override.albedo_color = color
	person.get_child(4).material_override.albedo_color = color

func change_shirt():
	shirt = (shirt + 1) % SHIRTS.size()
	paint_shirt(my_person, shirt)

func jump():
	if me.is_on_floor() and jailed == 0 and not riding:
		me.velocity.y = 6

func build_room(c, color, title, inside):
	add_part(self, c + Vector3(0, 0.06, 0), Vector3(9, 0.05, 9), Color.LIGHT_GRAY)
	make_box(c + Vector3(0, 1.25, 4.5), Vector3(9, 2.5, 0.3), color)
	make_box(c + Vector3(-4.5, 1.25, 0), Vector3(0.3, 2.5, 9), color)
	make_box(c + Vector3(4.5, 1.25, 0), Vector3(0.3, 2.5, 9), color)
	make_box(c + Vector3(-3, 1.25, -4.5), Vector3(3, 2.5, 0.3), color)
	make_box(c + Vector3(3, 1.25, -4.5), Vector3(3, 2.5, 0.3), color)
	for x in [-2.8, 0, 2.8]:
		make_box(c + Vector3(x, 0.45, 2.8), Vector3(1.4, 0.9, 2), inside)
		add_part(self, c + Vector3(x, 1, 3.4), Vector3(1.2, 0.2, 0.6), Color.WHITE)
	add_label(self, title, c + Vector3(0, 4, 0))

func build_extras():
	rain = CPUParticles3D.new()
	var drop = BoxMesh.new()
	drop.size = Vector3(0.03, 0.5, 0.03)
	var water = StandardMaterial3D.new()
	water.albedo_color = Color.LIGHT_BLUE
	water.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
	drop.material = water
	rain.mesh = drop
	rain.amount = 300
	rain.lifetime = 0.8
	rain.local_coords = false
	rain.emission_shape = CPUParticles3D.EMISSION_SHAPE_BOX
	rain.emission_box_extents = Vector3(18, 0.5, 18)
	rain.direction = Vector3.DOWN
	rain.spread = 0.0
	rain.initial_velocity_min = 16.0
	rain.initial_velocity_max = 20.0
	rain.emitting = false
	add_child(rain)
	coin_sound = make_sound(1200.0, 0.15)
	horn_sound = make_sound(350.0, 0.4)

func make_sound(freq, seconds):
	var count = int(22050 * seconds)
	var bytes = PackedByteArray()
	bytes.resize(count * 2)
	for i in count:
		bytes.encode_s16(i * 2, int(sin(i * TAU * freq / 22050.0) * 7000))
	var wav = AudioStreamWAV.new()
	wav.format = AudioStreamWAV.FORMAT_16_BITS
	wav.mix_rate = 22050
	wav.data = bytes
	var player = AudioStreamPlayer.new()
	player.stream = wav
	add_child(player)
	return player

func make_dog():
	var dog = Node3D.new()
	var fur = Color.SIENNA
	add_part(dog, Vector3(0, -0.55, 0), Vector3(0.4, 0.35, 0.8), fur)
	add_part(dog, Vector3(0, -0.3, 0.5), Vector3(0.35, 0.35, 0.35), fur)
	add_part(dog, Vector3(0, -0.36, 0.72), Vector3(0.18, 0.15, 0.15), Color.BLACK)
	add_part(dog, Vector3(0, -0.35, -0.5), Vector3(0.1, 0.35, 0.1), fur)
	for x in [-0.14, 0.14]:
		add_part(dog, Vector3(x, -0.07, 0.45), Vector3(0.08, 0.18, 0.08), Color.BLACK)
		for z in [-0.28, 0.28]:
			add_part(dog, Vector3(x, -0.82, z), Vector3(0.11, 0.3, 0.11), fur)
	dog.visible = false
	add_child(dog)
	return dog

func follow(dog, owner_node, delta):
	var goal = owner_node.position + Vector3(1.3, 0, 1.0)
	goal.y = owner_node.position.y - 1.1 + 0.98 * dog.scale.y
	var gap = goal - dog.position
	if gap.length() > 0.2:
		dog.rotation.y = atan2(gap.x, gap.z)
	dog.position = dog.position.lerp(goal, min(delta * 4, 1.0))

func pose(person, kind):
	var on = kind == 1
	if kind == 2:
		person.get_child(3).rotation.x = -1.6
	elif kind == 3:
		person.get_child(1).rotation.x = -1.5
	var t = Time.get_ticks_msec() / 150.0
	person.get_child(2).rotation.z = -2.5 + sin(t) * 0.4 if on else 0.0
	person.get_child(3).rotation.z = 2.5 + sin(t) * 0.4 if on else 0.0
	person.position.y = abs(sin(t)) * 0.3 if on else 0.0

func toggle_dance():
	dancing = not dancing

func press_horn():
	horn_sound.play()
	honk.rpc()

@rpc("any_peer", "unreliable")
func honk():
	var id = multiplayer.get_remote_sender_id()
	if avatars.has(id) and avatars[id]["node"].position.distance_to(me.position) < 30 and not horn_sound.playing:
		horn_sound.play()

func build_palm(at):
	var trunk = wheel(0.2, 4.0)
	trunk.top_radius = 0.12
	add_shape(self, trunk, at + Vector3(0, 2, 0), Color.PERU)
	for i in 7:
		var leaf = add_shape(self, ball(0.5), at + Vector3(0, 4, 0), Color.FOREST_GREEN)
		leaf.rotation = Vector3(0.45, i * TAU / 7, 0)
		leaf.scale = Vector3(0.5, 0.12, 2.6)
		leaf.position += leaf.basis.z.normalized() * 1.1

func build_station():
	add_part(self, STATION + Vector3(0, 0.07, 0), Vector3(9, 0.05, 9), Color.DARK_GRAY)
	add_part(self, STATION + Vector3(0, 4, 0), Vector3(8, 0.4, 8), Color.HOT_PINK)
	for x in [-3.5, 3.5]:
		add_part(self, STATION + Vector3(x, 2, 3.5), Vector3(0.3, 4, 0.3), Color.WHITE)
		make_box(STATION + Vector3(x / 2, 0.7, 0), Vector3(0.7, 1.4, 0.5), Color.RED)
	add_label(self, "بنزين ميامي", STATION + Vector3(0, 5.2, 0))

func build_tower(at, height, paint):
	make_box(at, Vector3(10, height, 10), paint)
	var glass = Color(0.55, 0.75, 0.9)
	var tall = max(height - 3.5, 1.0)
	for offset in [-3, 0, 3]:
		shine(add_part(self, Vector3(at.x + offset, 2.8 + tall / 2.0, at.z), Vector3(1.6, tall, 10.1), glass), 0.7, 0.12)
		shine(add_part(self, Vector3(at.x, 2.8 + tall / 2.0, at.z + offset), Vector3(10.1, tall, 1.6), glass), 0.7, 0.12)
	add_part(self, Vector3(at.x, height + 0.25, at.z), Vector3(10.6, 0.5, 10.6), Color.DARK_SLATE_GRAY)
	add_part(self, Vector3(at.x + 2, height + 1, at.z - 2), Vector3(2.5, 1.2, 2), Color.LIGHT_GRAY)
	for side in [-5.05, 5.05]:
		add_part(self, Vector3(at.x, 1.1, at.z + side), Vector3(2, 2.2, 0.15), Color.SADDLE_BROWN)

# مجسمات جاهزة لو اتحطت في فولدر models
func load_pack(folder):
	var found = []
	var path = "res://models/" + folder
	if not DirAccess.dir_exists_absolute(path):
		return found
	for file in ResourceLoader.list_directory(path):
		if file.get_extension().to_lower() in ["glb", "gltf"]:
			var scene = load(path + "/" + file)
			if scene is PackedScene:
				found.append(scene)
	return found

func collect_bounds(node, xform, boxes):
	if node is MeshInstance3D and node.mesh != null:
		boxes.append(xform * node.mesh.get_aabb())
	for child in node.get_children():
		var next = xform * child.transform if child is Node3D else xform
		collect_bounds(child, next, boxes)

# يظبط حجم المجسم على المساحة المطلوبة ويخلي أسفله على الأرض
func fit_model(scene, size):
	var holder = Node3D.new()
	var model = scene.instantiate()
	holder.add_child(model)
	var boxes = []
	collect_bounds(model, Transform3D.IDENTITY, boxes)
	var height = 2.0
	if not boxes.is_empty():
		var total = boxes[0]
		for box in boxes:
			total = total.merge(box)
		var k = size / max(total.size.x, total.size.z, 0.01)
		model.scale = Vector3.ONE * k
		model.position = -Vector3(total.get_center().x, total.position.y, total.get_center().z) * k
		height = total.size.y * k
	holder.set_meta("height", height)
	return holder

func add_collision(scene, at, size):
	var holder = fit_model(scene, size)
	holder.position = at
	add_child(holder)
	var height = holder.get_meta("height")
	var body = StaticBody3D.new()
	body.position = at + Vector3(0, height / 2.0, 0)
	var shape = CollisionShape3D.new()
	shape.shape = BoxShape3D.new()
	shape.shape.size = Vector3(size, height, size)
	body.add_child(shape)
	add_child(body)

func build_park(center, rng):
	add_part(self, center + Vector3(0, 0.05, 0), Vector3(30, 0.05, 30), Color.LAWN_GREEN)
	add_part(self, center + Vector3(0, 0.15, 0), Vector3(8, 0.2, 8), Color.DEEP_SKY_BLUE)
	for i in 10:
		var at = center + Vector3(rng.randf_range(-13, 13), 0, rng.randf_range(-13, 13))
		add_shape(self, wheel(0.22, 2.2), at + Vector3(0, 1.1, 0), Color.SADDLE_BROWN)
		for leaf in [Vector3(0, 2.9, 0), Vector3(0.7, 2.5, 0.2), Vector3(-0.6, 2.5, -0.3), Vector3(0, 3.6, 0)]:
			add_shape(self, ball(0.9), at + leaf, Color(0.22, 0.5, 0.2))
		var bush = fit_model(load("res://models/props/bush.gltf"), 1.0)
		bush.position = at + Vector3(1.6, 0, 1.2)
		add_child(bush)
	for side in [-6, 6]:
		var bench = fit_model(load("res://models/props/bench.gltf"), 2.0)
		bench.position = center + Vector3(side, 0, 0)
		bench.rotation.y = -sign(side) * PI / 2
		add_child(bench)

func map_dot(at, color, size):
	var offset = Vector2(at.x - me.position.x, at.z - me.position.z)
	minimap.draw_circle(offset.limit_length(104.0), size, color)

func draw_map():
	if me == null:
		return
	var middle = minimap.size / 2
	var radius = 110.0
	minimap.draw_set_transform(middle, cam_yaw, Vector2.ONE)
	minimap.draw_circle(Vector2.ZERO, radius, Color(0.08, 0.11, 0.14, 0.92))
	for r in ROADS:
		var dx = r - me.position.x
		if abs(dx) < radius:
			var half = sqrt(radius * radius - dx * dx)
			minimap.draw_line(Vector2(dx, -half), Vector2(dx, half), Color(0.55, 0.58, 0.62), 7)
		var dz = r - me.position.z
		if abs(dz) < radius:
			var wide = sqrt(radius * radius - dz * dz)
			minimap.draw_line(Vector2(-wide, dz), Vector2(wide, dz), Color(0.55, 0.58, 0.62), 7)
	minimap.draw_arc(Vector2.ZERO, radius, 0.0, TAU, 64, Color.WHITE, 4)
	map_dot(Vector3(-10, 0, 28), Color.ORANGE, 5)
	map_dot(STATION, Color.RED, 5)
	map_dot(Vector3(30, 0, 30), Color.HOT_PINK, 5)
	for at in ATMS:
		map_dot(at, Color.LIME_GREEN, 3)
	for at in BIZ_AT:
		map_dot(at, Color.AQUA, 4)
	for at in HOUSE_AT:
		map_dot(at, Color.BEIGE, 4)
	if chest.visible:
		map_dot(chest.position, Color.MAGENTA, 7)
	if target_mark.visible:
		map_dot(target_mark.position, Color.YELLOW, 6)
	if ping_time > 0:
		map_dot(ping_at, Color.RED, 8)
	for id in avatars:
		map_dot(avatars[id]["node"].position, Color.CORNFLOWER_BLUE, 4)
	minimap.draw_set_transform(middle, 0.0, Vector2.ONE)
	var tip = facing + PI - cam_yaw
	var arrow = PackedVector2Array([Vector2(0, -11).rotated(-tip), Vector2(8, 8).rotated(-tip), Vector2(-8, 8).rotated(-tip)])
	minimap.draw_colored_polygon(arrow, Color.WHITE)

func make_mesh(mesh, color):
	var node = MeshInstance3D.new()
	node.mesh = mesh
	var mat = StandardMaterial3D.new()
	mat.albedo_color = color
	mat.roughness = 0.85
	mat.albedo_texture = grain_texture()
	mat.uv1_triplanar = true
	mat.uv1_scale = Vector3.ONE * 0.25
	node.material_override = mat
	return node

func make_box(pos, size, color):
	var box = StaticBody3D.new()
	box.position = pos
	var mesh = BoxMesh.new()
	mesh.size = size
	box.add_child(make_mesh(mesh, color))
	var shape = CollisionShape3D.new()
	shape.shape = BoxShape3D.new()
	shape.shape.size = size
	box.add_child(shape)
	add_child(box)

func add_label(parent, text, pos):
	var label = Label3D.new()
	label.text = text
	label.position = pos
	label.font_size = 64
	label.outline_size = 12
	label.billboard = BaseMaterial3D.BILLBOARD_ENABLED
	parent.add_child(label)
	return label

func add_part(parent, at, size, color):
	var mesh = BoxMesh.new()
	mesh.size = size
	var node = make_mesh(mesh, color)
	node.position = at
	parent.add_child(node)
	return node

func add_shape(parent, mesh, at, color):
	var node = make_mesh(mesh, color)
	node.position = at
	parent.add_child(node)
	return node

func capsule(radius, height):
	var mesh = CapsuleMesh.new()
	mesh.radius = radius
	mesh.height = height
	mesh.radial_segments = 12
	mesh.rings = 4
	return mesh

func ball(radius):
	var mesh = SphereMesh.new()
	mesh.radius = radius
	mesh.height = radius * 2
	mesh.radial_segments = 16
	mesh.rings = 8
	return mesh

func wheel(radius, width):
	var mesh = CylinderMesh.new()
	mesh.top_radius = radius
	mesh.bottom_radius = radius
	mesh.height = width
	mesh.radial_segments = 16
	return mesh

func make_limb(parent, at, radius, length, color, tip):
	var pivot = Node3D.new()
	pivot.position = at
	add_shape(pivot, capsule(radius, length), Vector3(0, -length / 2, 0), color)
	add_shape(pivot, ball(radius * 1.1), Vector3(0, -length, 0.04), tip)
	parent.add_child(pivot)

# أول 4 أبناء هم الرجلين والإيدين، والخامس الصدر
func make_person(color):
	var person = Node3D.new()
	var skin = Color.BURLYWOOD
	make_limb(person, Vector3(-0.17, -0.15, 0), 0.14, 0.75, Color.NAVY_BLUE, Color.BLACK)
	make_limb(person, Vector3(0.17, -0.15, 0), 0.14, 0.75, Color.NAVY_BLUE, Color.BLACK)
	make_limb(person, Vector3(-0.44, 0.5, 0), 0.11, 0.7, color, skin)
	make_limb(person, Vector3(0.44, 0.5, 0), 0.11, 0.7, color, skin)
	add_shape(person, capsule(0.32, 0.9), Vector3(0, 0.2, 0), color).scale = Vector3(1, 1, 0.65)
	add_shape(person, ball(0.22), Vector3(0, 0.87, 0), skin)
	var hair = add_shape(person, ball(0.23), Vector3(0, 0.94, -0.04), Color(0.12, 0.07, 0.03))
	hair.scale = Vector3(1.02, 0.8, 1.02)
	for x in [-0.1, 0.1]:
		add_shape(person, ball(0.04), Vector3(x * 0.8, 0.9, 0.2), Color.BLACK)
	add_shape(person, ball(0.04), Vector3(0, 0.84, 0.22), skin)
	add_part(person, Vector3(0, 0.76, 0.2), Vector3(0.11, 0.025, 0.02), Color.DARK_RED)
	var holder = Node3D.new()
	holder.name = "hat"
	holder.position = Vector3(0, 1.17, 0)
	person.add_child(holder)
	return person

const CAR_LOOKS = ["hatchback", "sedan", "stationwagon", "sedan", "sedan"]

func set_car_model(car, kind, tint = Color.WHITE):
	for child in car.get_children():
		car.remove_child(child)
		child.queue_free()
	var model = fit_model(load("res://models/cars/car_%s.gltf" % kind), 3.2)
	model.position.y = -1.1
	car.add_child(model)
	if tint != Color.WHITE:
		tint_body(model, "car_" + kind, tint)

# يلوّن جسم العربية بس من غير العجل
func tint_body(node, body_name, tint):
	if node is MeshInstance3D and str(node.name) == body_name:
		var mat = node.mesh.surface_get_material(0).duplicate()
		mat.albedo_color = tint
		node.material_override = mat
	for child in node.get_children():
		tint_body(child, body_name, tint)

func make_car(_paint):
	var car = Node3D.new()
	set_car_model(car, "sedan")
	car.visible = false
	return car

func animate(person, moving):
	var swing = sin(Time.get_ticks_msec() / 100.0) * 0.7 if moving else 0.0
	person.get_child(0).rotation.x = swing
	person.get_child(1).rotation.x = -swing
	person.get_child(2).rotation.x = -swing
	person.get_child(3).rotation.x = swing

func toggle_ride():
	if riding:
		riding = false
		car_speed = 0.0
		return
	if jailed > 0:
		return
	var my_id = multiplayer.get_unique_id()
	var owns = roster.has(my_id) and roster[my_id]["car"] > 0
	var close = false
	for at in PARKED:
		if me.position.distance_to(at) < 4:
			close = true
	if owns or close:
		riding = true
		car_speed = 0.0
	else:
		add_line("اشتري عربية أو قرب من عربية واقفة")

# العصاية: فوق وتحت بنزين وفرامل، يمين وشمال دريكسيون
func drive(delta, top):
	car_speed = move_toward(car_speed, -move.y * top, 18.0 * delta)
	var grip = clamp(abs(car_speed) / 6.0, 0.0, 1.0)
	facing -= move.x * 2.4 * delta * grip * sign(car_speed)
	me.velocity.x = sin(facing) * car_speed
	me.velocity.z = cos(facing) * car_speed
	if look_finger == -1:
		cam_yaw = lerp_angle(cam_yaw, facing + PI, min(delta * 2.5, 1.0))

func _process(delta):
	var day = fmod(Time.get_unix_time_from_system(), 240.0) / 240.0
	var light = clamp(0.5 + 0.45 * sin(day * TAU), 0.1, 0.85)
	sun.light_energy = light
	if hud.visible:
		minimap.queue_redraw()
		stick.queue_redraw()
	update_life()
	var night = light < 0.4
	lamp_mat.albedo_color = Color.YELLOW if night else Color.GRAY
	lamp_mat.emission_enabled = night
	lamp_mat.emission = Color.YELLOW
	sky.background_color = Color(0.04, 0.05, 0.12).lerp(Color.SKY_BLUE, light)
	var glow = 0.15 + 0.4 * light
	sky.ambient_light_color = Color(glow, glow, glow)
	sky.fog_light_color = sky.background_color
	sun.rotation_degrees.x = -lerp(18.0, 60.0, light)
	# السما بتتحدث كل شوية بس عشان الأداء
	var step = int(light * 20)
	if step != sky_step:
		sky_step = step
		sky_paint.sky_top_color = Color(0.01, 0.02, 0.07).lerp(Color(0.18, 0.4, 0.75), light)
		sky_paint.sky_horizon_color = Color(0.05, 0.06, 0.12).lerp(Color(0.72, 0.78, 0.86), light)
		sky_paint.ground_horizon_color = sky_paint.sky_horizon_color
		sky_paint.ground_bottom_color = Color(0.1, 0.1, 0.1)
	for id in avatars:
		var a = avatars[id]
		var moving = a["node"].position.distance_to(a["goal"]) > 0.05
		a["node"].position = a["node"].position.lerp(a["goal"], min(delta * 12, 1.0))
		animate(a["person"], moving)
		pose(a["person"], a["dance"])
		follow(a["dog"], a["node"], delta)
	var hours = fmod(day * 24.0 + 6.0, 24.0)
	if clock_label != null:
		clock_label.text = "%02d:%02d" % [int(hours), int(fmod(hours, 1.0) * 60)]
	ferris.rotation.z += delta * 0.25
	var raining = fmod(Time.get_unix_time_from_system(), 300.0) < 60.0
	rain.emitting = raining and hud.visible
	if me != null:
		rain.position = me.position + Vector3(0, 11, 0)
		follow(my_dog, me, delta)

# ---------- الناس والمرور ----------

# أماكنهم محسوبة من الوقت، فتبقى متقاربة عند كل اللاعبين
func build_life():
	var shirts = [Color.RED, Color.ORANGE, Color.PURPLE, Color.SEA_GREEN, Color.HOT_PINK, Color.GOLD]
	for i in 50:
		var person = make_person(shirts[i % shirts.size()])
		add_child(person)
		walkers.append(person)
	for i in 27:
		var car = make_car(Color.WHITE)
		set_car_model(car, ["hatchback", "sedan", "stationwagon", "taxi", "police"][i % 5])
		car.visible = true
		add_child(car)
		traffic.append(car)

func move_along(node, i, speed, side, height):
	var forward = 1.0 if i % 2 == 0 else -1.0
	var along = fposmod(Time.get_unix_time_from_system() * speed * forward + i * 37.0, 390.0) - 195.0
	var road = ROADS[i % ROADS.size()]
	if int(i / 5) % 2 == 0:
		node.position = Vector3(road + side * forward, height, along)
		node.rotation.y = 0.0 if forward > 0 else PI
	else:
		node.position = Vector3(along, height, road - side * forward)
		node.rotation.y = PI / 2 if forward > 0 else -PI / 2

func update_life():
	for i in walkers.size():
		move_along(walkers[i], i, 2.0, 4.7, 1.1)
		animate(walkers[i], true)
	for i in traffic.size():
		move_along(traffic[i], i, 10.0, 2.0, 1.1)

func draw_stick():
	var base = start
	if finger == -1:
		base = Vector2(150, stick.size.y - 150)
	stick.draw_circle(base, 90, Color(1, 1, 1, 0.18))
	stick.draw_circle(base + move * 70, 40, Color(1, 1, 1, 0.55))

func zoom_camera():
	cam_far = not cam_far

# ---------- الواجهة ----------

func button(parent, text, action):
	var b = Button.new()
	b.text = text
	b.custom_minimum_size = Vector2(190, 56)
	b.pressed.connect(action)
	parent.add_child(b)
	return b

func label_ui(parent, text):
	var l = Label.new()
	l.text = text
	parent.add_child(l)
	return l

func field(parent, hint):
	var f = LineEdit.new()
	f.placeholder_text = hint
	f.custom_minimum_size = Vector2(420, 56)
	parent.add_child(f)
	return f

func build_ui():
	var layer = CanvasLayer.new()
	add_child(layer)
	var theme = Theme.new()
	theme.default_font_size = 24
	style_theme(theme)

	menu = CenterContainer.new()
	menu.theme = theme
	menu.set_anchors_preset(Control.PRESET_FULL_RECT)
	layer.add_child(menu)
	var col = VBoxContainer.new()
	menu.add_child(col)
	label_ui(col, RULES)
	var title = label_ui(col, "MIAMI RP")
	title.add_theme_font_size_override("font_size", 52)
	title.modulate = Color.HOT_PINK
	title.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	name_edit = field(col, "اسم شخصيتك")
	pass_edit = field(col, "الباسورد")
	pass_edit.secret = true
	button(col, "موافق على القوانين - استضافة", host)
	ip_edit = field(col, "عنوان صاحب السيرفر (مثال 192.168.1.5)")
	button(col, "موافق على القوانين - دخول", connect_to)
	menu_msg = label_ui(col, "")

	hud = Control.new()
	# يمنع الواجهة إنها تتقلب لما لغة الموبايل عربي
	hud.layout_direction = Control.LAYOUT_DIRECTION_LTR
	hud.theme = theme
	hud.set_anchors_preset(Control.PRESET_FULL_RECT)
	hud.mouse_filter = Control.MOUSE_FILTER_IGNORE
	hud.visible = false
	layer.add_child(hud)

	stick = Control.new()
	stick.set_anchors_preset(Control.PRESET_FULL_RECT)
	stick.mouse_filter = Control.MOUSE_FILTER_IGNORE
	stick.draw.connect(draw_stick)
	hud.add_child(stick)

	var version = label_ui(menu.get_child(0), "ميامي RP - نسخة 22")
	version.modulate = Color.YELLOW
	info = label_ui(hud, "")
	info.position = Vector2(20, 10)
	info.add_theme_font_size_override("font_size", 20)
	log_box = label_ui(hud, "")
	log_box.position = Vector2(20, 110)

	minimap = Control.new()
	minimap.mouse_filter = Control.MOUSE_FILTER_IGNORE
	minimap.set_anchors_preset(Control.PRESET_CENTER_TOP)
	minimap.offset_left = -110
	minimap.offset_right = 110
	minimap.offset_top = 10
	minimap.offset_bottom = 230
	minimap.draw.connect(draw_map)
	hud.add_child(minimap)

	var side = GridContainer.new()
	side.columns = 4
	side.set_anchors_and_offsets_preset(Control.PRESET_TOP_RIGHT)
	side.grow_horizontal = Control.GROW_DIRECTION_BEGIN
	hud.add_child(side)
	button(side, "الوظايف", func(): open_panel(jobs_panel))
	button(side, "المتجر", func(): open_panel(shop_panel))
	button(side, "سباق", func(): act.rpc_id(1, "race"))
	button(side, "اقبض", func(): act.rpc_id(1, "arrest"))
	button(side, "غير لبسك", change_shirt)
	button(side, "ارقص", toggle_dance)
	button(side, "كلاكس", press_horn)
	button(side, "العصابات", func(): open_panel(gang_panel))
	button(side, "أفعال", func(): open_panel(action_panel))
	button(side, "بنزين 50", func(): act.rpc_id(1, "fuel"))
	var admin_button = button(side, "أدمن", open_admin)
	admin_button.name = "admin"
	button(side, "التليفون", open_phone)
	button(side, "البنك", func(): open_panel(bank_panel))
	button(side, "شراء/قفل", func(): act.rpc_id(1, "property"))
	button(side, "الخريطة", toggle_map)
	button(side, "صيد", func(): act.rpc_id(1, "fish"))
	button(side, "العجلة 30", func(): act.rpc_id(1, "ferris"))
	button(side, "عالج", func(): act.rpc_id(1, "heal"))
	button(side, "رقّي", func(): act.rpc_id(1, "promote"))
	for b in side.get_children():
		b.custom_minimum_size = Vector2(130, 48)
		b.add_theme_font_size_override("font_size", 18)
	button(side, "قرب / بعد", zoom_camera)
	button(side, "كل", func(): act.rpc_id(1, "eat"))

	button(side, "الجرافيك", toggle_graphics)
	button(side, "الحساسية", change_sensitivity)
	var last = side.get_child(side.get_child_count() - 1)
	for b in [side.get_child(side.get_child_count() - 2), last]:
		b.custom_minimum_size = Vector2(130, 48)
		b.add_theme_font_size_override("font_size", 18)
	# القائمة مقفولة عشان الشاشة تبقى فاضية
	side.offset_top = 170
	side.visible = false
	var quick = HBoxContainer.new()
	quick.set_anchors_and_offsets_preset(Control.PRESET_TOP_RIGHT)
	quick.grow_horizontal = Control.GROW_DIRECTION_BEGIN
	hud.add_child(quick)
	var use_button = button(quick, "استخدم", func(): act.rpc_id(1, "use"))
	var ride_button = button(quick, "اركب / انزل", toggle_ride)
	var menu_button = button(quick, "القائمة", func(): side.visible = not side.visible)
	for b in [use_button, ride_button, menu_button]:
		b.custom_minimum_size = Vector2(130, 56)

	var job_items = []
	for job in JOBS:
		job_items.append([JOBS[job], job])
	jobs_panel = make_panel(job_items)
	var shop_items = [["بيت - 1000", "house"], ["درع - 500", "armor"]]
	for i in CARS.size():
		shop_items.append(["عربية %s - %d" % [CARS[i][0], CARS[i][1]], "car:%d" % i])
	for i in PETS.size():
		shop_items.append(["%s - %d" % [PETS[i][0], PETS[i][1]], "pet:%d" % i])
	for i in HATS.size():
		shop_items.append(["%s - %d" % [HATS[i][0], HATS[i][1]], "hat:%d" % i])
	for i in FOODS.size():
		shop_items.append(["أكل %s - %d" % [FOODS[i][0], FOODS[i][1]], "food:%d" % i])
	shop_panel = make_panel(shop_items)

	var gang_items = []
	for i in GANGS.size():
		gang_items.append([GANGS[i][0], "gang:%d" % i])
	gang_panel = make_panel(gang_items)
	var action_items = []
	for i in ACTIONS.size():
		action_items.append([ACTIONS[i], "do:%d" % i])
	action_panel = make_panel(action_items)
	admin_panel = CenterContainer.new()
	admin_panel.set_anchors_preset(Control.PRESET_FULL_RECT)
	admin_panel.mouse_filter = Control.MOUSE_FILTER_IGNORE
	admin_panel.visible = false
	hud.add_child(admin_panel)

	bank_panel = make_panel([["إيداع الكل", "bank:dep"], ["سحب 100", "bank:100"], ["سحب 1000", "bank:1000"], ["سحب الكل", "bank:all"]])
	phone_panel = CenterContainer.new()
	phone_panel.set_anchors_preset(Control.PRESET_FULL_RECT)
	phone_panel.mouse_filter = Control.MOUSE_FILTER_IGNORE
	phone_panel.visible = false
	hud.add_child(phone_panel)
	health_bar = make_bar(Vector2(20, 276), Color.CRIMSON)
	armor_bar = make_bar(Vector2(20, 304), Color.LIGHT_GRAY)
	clock_label = label_ui(hud, "")
	clock_label.position = Vector2(250, 270)
	speed_label = label_ui(hud, "")
	speed_label.position = Vector2(250, 305)
	food_bar = make_bar(Vector2(20, 220), Color.ORANGE)
	fuel_bar = make_bar(Vector2(20, 248), Color.RED)
	money_label = label_ui(hud, "")
	money_label.position = Vector2(250, 228)
	money_label.modulate = Color.LIME_GREEN
	money_label.add_theme_font_size_override("font_size", 34)
	log_box.position = Vector2(20, 395)
	needs_label = label_ui(hud, "")
	needs_label.position = Vector2(20, 338)
	needs_label.add_theme_font_size_override("font_size", 20)

	var fight = HBoxContainer.new()
	fight.set_anchors_and_offsets_preset(Control.PRESET_BOTTOM_RIGHT)
	fight.grow_horizontal = Control.GROW_DIRECTION_BEGIN
	fight.grow_vertical = Control.GROW_DIRECTION_BEGIN
	hud.add_child(fight)
	round_button(fight, "لكمة", Color.CRIMSON, strike.bind(2, "punch"))
	round_button(fight, "ركلة", Color.DARK_ORANGE, strike.bind(3, "kick"))
	round_button(fight, "نط", Color.ROYAL_BLUE, jump)
	round_button(fight, "جري", Color.SEA_GREEN, toggle_run)

	big_map = Control.new()
	big_map.set_anchors_preset(Control.PRESET_FULL_RECT)
	big_map.visible = false
	big_map.draw.connect(draw_big_map)
	hud.add_child(big_map)
	var close = button(big_map, "قفل الخريطة", toggle_map)
	close.position = Vector2(20, 20)

	var bottom = HBoxContainer.new()
	bottom.set_anchors_and_offsets_preset(Control.PRESET_CENTER_BOTTOM)
	bottom.grow_horizontal = Control.GROW_DIRECTION_BOTH
	bottom.grow_vertical = Control.GROW_DIRECTION_BEGIN
	hud.add_child(bottom)
	chat_edit = field(bottom, "اكتب رسالة")
	button(bottom, "إرسال", send_chat)
	chat_edit.custom_minimum_size = Vector2(260, 56)
	arrange_hud()
	for b in fight.get_children():
		b.custom_minimum_size = Vector2(84, 84)

func make_panel(items):
	var center = CenterContainer.new()
	center.set_anchors_preset(Control.PRESET_FULL_RECT)
	center.mouse_filter = Control.MOUSE_FILTER_IGNORE
	center.visible = false
	hud.add_child(center)
	var panel = PanelContainer.new()
	center.add_child(panel)
	var grid = GridContainer.new()
	grid.columns = 4
	panel.add_child(grid)
	for item in items:
		var what = item[1]
		var b = button(grid, item[0], pick.bind(what, center))
		b.custom_minimum_size = Vector2(230, 52)
		b.add_theme_font_size_override("font_size", 20)
	button(grid, "قفل", func(): center.visible = false)
	return center

@rpc("authority", "reliable")
func refuel():
	fuel = 100.0
	add_line("التانك اتملى")

func admin_action(id, ban):
	if not multiplayer.is_server() or not roster.has(id):
		return
	if ban:
		bans.append(address(id))
		store()
	kick(id, "الأدمن طردك")
	admin_panel.visible = false

func open_admin():
	for child in admin_panel.get_children():
		child.queue_free()
	var box = PanelContainer.new()
	admin_panel.add_child(box)
	var col = VBoxContainer.new()
	box.add_child(col)
	label_ui(col, "لوحة الأدمن")
	for id in roster:
		if id == 1:
			continue
		var row = HBoxContainer.new()
		col.add_child(row)
		label_ui(row, roster[id]["name"])
		button(row, "طرد", admin_action.bind(id, false))
		button(row, "حظر", admin_action.bind(id, true))
		button(row, "قائد", set_leader.bind(id, true))
		button(row, "فصل", set_leader.bind(id, false))
	button(col, "قفل", func(): admin_panel.visible = false)
	open_panel(admin_panel)

func pick(what, panel):
	act.rpc_id(1, what)
	panel.visible = false

func open_panel(panel):
	var show_it = not panel.visible
	for other in [jobs_panel, shop_panel, gang_panel, action_panel, admin_panel, bank_panel, phone_panel]:
		other.visible = false
	panel.visible = show_it

func set_hat(person, tier):
	var holder = person.get_node("hat")
	if holder.get_meta("tier", 0) == tier:
		return
	holder.set_meta("tier", tier)
	for child in holder.get_children():
		child.queue_free()
	if tier == 0:
		return
	var item = HATS[tier - 1]
	var color = item[3]
	if item[2] == 0:
		add_part(holder, Vector3(0, 0, 0), Vector3(0.5, 0.18, 0.5), color)
		add_part(holder, Vector3(0, -0.05, 0.35), Vector3(0.4, 0.05, 0.3), color)
	elif item[2] == 1:
		add_shape(holder, wheel(0.2, 0.35), Vector3(0, 0.1, 0), color)
	elif item[2] == 2:
		add_shape(holder, ball(0.32), Vector3(0, -0.05, 0), color)
	elif item[2] == 3:
		add_shape(holder, wheel(0.45, 0.04), Vector3(0, 0, 0), color)
		add_shape(holder, wheel(0.24, 0.4), Vector3(0, 0.2, 0), color)
	else:
		add_shape(holder, wheel(0.24, 0.12), Vector3(0, 0.05, 0), color)
		for x in [-0.18, 0, 0.18]:
			add_shape(holder, ball(0.07), Vector3(x, 0.2, 0.1), color)

func paint_car(car, tier):
	if tier > 0 and car.get_meta("tier", 0) != tier:
		car.set_meta("tier", tier)
		set_car_model(car, CAR_LOOKS[tier - 1], CARS[tier - 1][3] if tier >= 4 else Color.WHITE)

func dress_pet(dog, tier):
	if tier == 0:
		return
	var item = PETS[tier - 1]
	dog.scale = Vector3.ONE * item[2]
	for child in dog.get_children():
		if child.material_override.albedo_color != Color.BLACK:
			child.material_override.albedo_color = item[3]

func make_bar(at, color):
	var bar = ProgressBar.new()
	bar.position = at
	bar.size = Vector2(200, 22)
	bar.show_percentage = false
	bar.value = 100
	var fill = StyleBoxFlat.new()
	fill.bg_color = color
	bar.add_theme_stylebox_override("fill", fill)
	bar.mouse_filter = Control.MOUSE_FILTER_IGNORE
	hud.add_child(bar)
	return bar

func send_chat():
	if chat_edit.text.strip_edges() != "":
		say.rpc_id(1, chat_edit.text)
	chat_edit.text = ""
	chat_edit.release_focus()

# ---------- التحديث الإجباري ----------

func check_update():
	if UPDATE_URL == "":
		return
	var http = HTTPRequest.new()
	add_child(http)
	http.request_completed.connect(on_update)
	http.request(UPDATE_URL)

func on_update(result, code, _headers, body):
	if result != HTTPRequest.RESULT_SUCCESS or code != 200:
		return
	var latest = JSON.parse_string(body.get_string_from_utf8())
	if latest is Dictionary and int(latest.get("version", 0)) > VERSION:
		var link = str(latest.get("link", "")).strip_edges()
		if link.begins_with("https://"):
			block_game(link, str(latest.get("notes", "")))

# شاشة تغطي اللعبة كلها لحد ما اللاعب يحدّث
func block_game(link, notes = ""):
	if not link.begins_with("https://"):
		return
	var layer = CanvasLayer.new()
	layer.layer = 10
	add_child(layer)
	var back = ColorRect.new()
	back.color = Color.BLACK
	back.set_anchors_preset(Control.PRESET_FULL_RECT)
	layer.add_child(back)
	var center = CenterContainer.new()
	center.set_anchors_preset(Control.PRESET_FULL_RECT)
	back.add_child(center)
	var col = VBoxContainer.new()
	center.add_child(col)
	label_ui(col, "فيه تحديث جديد ولازم تنزله")
	if notes != "":
		label_ui(col, notes)
	button(col, "تحميل التحديث", func(): OS.shell_open(link))

# ---------- الاتصال ----------

func host():
	my_name = name_edit.text.strip_edges().left(16)
	my_pass = pass_edit.text
	if my_pass.length() < 3:
		menu_msg.text = "الباسورد 3 حروف على الأقل"
		return
	if my_name == "":
		menu_msg.text = "اكتب اسمك الأول"
		return
	if OS.has_feature("web"):
		start_game()
		add_line("نسخة الويب الاحتياطية: تجول فردي — اللعب الجماعي ENet متاح على APK")
		return
	var peer = ENetMultiplayerPeer.new()
	if peer.create_server(PORT, 64) != OK:
		menu_msg.text = "مقدرتش أفتح السيرفر"
		return
	multiplayer.multiplayer_peer = peer
	load_save()
	if data.has(my_name) and data[my_name].get("pass", "") not in ["", my_pass.sha256_text()]:
		menu_msg.text = "الباسورد غلط"
		multiplayer.multiplayer_peer = null
		return
	start_game()
	var ips = []
	for ip in IP.get_local_addresses():
		if ip.begins_with("192.168.") or ip.begins_with("10."):
			ips.append(ip)
	add_line("عنوان السيرفر: " + " / ".join(ips))
	add_line("أوامر الأدمن: /طرد اسم  أو  /حظر اسم")
	register(1, my_name)
	data[my_name]["pass"] = my_pass.sha256_text()
	store()

func connect_to():
	if OS.has_feature("web"):
		menu_msg.text = "اللعب الجماعي ENet متاح على APK — اضغط إنشاء سيرفر للتجول فرديًا هنا"
		return
	my_name = name_edit.text.strip_edges().left(16)
	my_pass = pass_edit.text
	if my_pass.length() < 3:
		menu_msg.text = "الباسورد 3 حروف على الأقل"
		return
	if my_name == "" or ip_edit.text.strip_edges() == "":
		menu_msg.text = "اكتب اسمك والعنوان"
		return
	var peer = ENetMultiplayerPeer.new()
	if peer.create_client(ip_edit.text.strip_edges(), PORT) != OK:
		menu_msg.text = "العنوان غلط"
		return
	multiplayer.multiplayer_peer = peer
	menu_msg.text = "جاري الاتصال..."

func start_game():
	menu.visible = false
	hud.visible = true
	if me == null:
		me = CharacterBody3D.new()
		var shape = CollisionShape3D.new()
		shape.shape = CapsuleShape3D.new()
		me.add_child(shape)
		my_person = make_person(Color.WHITE_SMOKE)
		me.add_child(my_person)
		my_car = make_car(Color.CRIMSON)
		me.add_child(my_car)
		my_dog = make_dog()
		add_child(me)
	me.position = Vector3(randf_range(-3, 3), 1.1, randf_range(-3, 3))

func leave(reason):
	multiplayer.multiplayer_peer = null
	for id in avatars:
		avatars[id]["node"].queue_free()
		avatars[id]["dog"].queue_free()
	avatars.clear()
	riding = false
	roster.clear()
	jailed = 0.0
	target_mark.visible = false
	target_prop.visible = false
	chest.visible = false
	treasure = null
	hud.visible = false
	menu.visible = true
	menu_msg.text = reason

# ---------- منطق السيرفر ----------

func load_save():
	if FileAccess.file_exists(SAVE):
		var saved = JSON.parse_string(FileAccess.get_file_as_string(SAVE))
		if saved is Dictionary:
			data = saved.get("players", {})
			bans = saved.get("bans", [])
			biz = saved.get("biz", {})
			houses = saved.get("houses", {})

func store():
	var file = FileAccess.open(SAVE, FileAccess.WRITE)
	file.store_string(JSON.stringify({"players": data, "bans": bans, "biz": biz, "houses": houses}))

func sender():
	var id = multiplayer.get_remote_sender_id()
	return 1 if id == 0 else id

func address(id):
	if id == 1:
		return "host"
	return multiplayer.multiplayer_peer.get_peer(id).get_remote_address()

func find_id(player_name):
	for id in roster:
		if roster[id]["name"] == player_name:
			return id
	return 0

@rpc("any_peer", "reliable")
func join(player_name, version, password):
	if not multiplayer.is_server():
		return
	var id = sender()
	var clean = str(player_name).strip_edges().left(16)
	if roster.has(id):
		return
	if version != VERSION:
		kick(id, "نسختك مختلفة عن السيرفر. لازم تحدّث اللعبة")
	elif address(id) in bans:
		kick(id, "أنت محظور من السيرفر")
	elif data.has(clean) and data[clean].get("pass", "") not in ["", str(password).sha256_text()]:
		kick(id, "الباسورد غلط")
	elif clean == "" or find_id(clean) != 0:
		kick(id, "الاسم مستخدم، اختار غيره")
	else:
		register(id, clean)
		data[clean]["pass"] = str(password).sha256_text()
		store()

func register(id, player_name):
	if not data.has(player_name):
		data[player_name] = {"money": 0, "car": 0, "house": false, "pet": 0, "hat": 0, "xp": 0}
	var saved = data[player_name]
	roster[id] = {"name": player_name, "money": int(saved["money"]), "car": int(saved.get("car", 0)), "hat": int(saved.get("hat", 0)), "house": saved["house"], "job": "", "day": Time.get_date_string_from_system(), "fish_at": 0, "water": int(saved.get("water", 100)), "energy": int(saved.get("energy", 100)), "clean": int(saved.get("clean", 100)), "hp": 100, "armor": int(saved.get("armor", 0)), "bank": int(saved.get("bank", 0)), "rank": int(saved.get("rank", 0)), "punch_at": 0, "gang": int(saved.get("gang", 0)), "stage": 0, "race": -1, "food": 100, "pet": int(saved.get("pet", 0)), "xp": int(saved.get("xp", 0)), "target": null, "jail_until": 0, "pos": Vector3.ZERO}
	if id != 1:
		entered.rpc_id(id)
	if saved.get("day", "") != roster[id]["day"]:
		roster[id]["money"] += 200
		tell(id, "هدية النهارده 200")
	sync_all()
	world.rpc(biz, houses)
	message.rpc(player_name + " دخل المدينة")
	if id != 1 and treasure != null:
		show_treasure.rpc_id(id, true, treasure)

func sync_all():
	var public = {}
	for id in roster:
		var p = roster[id]
		data[p["name"]] = {"pass": data.get(p["name"], {}).get("pass", ""), "day": p["day"], "water": p["water"], "energy": p["energy"], "clean": p["clean"], "gang": p["gang"], "rank": p["rank"], "bank": p["bank"], "armor": p["armor"], "money": p["money"], "car": p["car"], "house": p["house"], "pet": p["pet"], "hat": p["hat"], "xp": p["xp"]}
		public[id] = {"name": p["name"], "water": p["water"], "energy": p["energy"], "clean": p["clean"], "gang": p["gang"], "rank": p["rank"], "bank": p["bank"], "armor": p["armor"], "hp": p["hp"], "money": p["money"], "car": p["car"], "house": p["house"], "job": p["job"], "food": p["food"], "pet": p["pet"], "hat": p["hat"], "xp": p["xp"]}
	store()
	update_roster.rpc(public)

func random_point():
	var along = randf_range(-190, 190)
	var road = ROADS.pick_random()
	if randf() < 0.5:
		return Vector3(road + randf_range(-3, 3), 0.5, along)
	return Vector3(along, 0.5, road + randf_range(-3, 3))

func tell(id, text):
	if id == 1:
		message(text)
	else:
		message.rpc_id(id, text)

func set_target(id, point, kind = "coin"):
	roster[id]["target"] = point
	var shown = point if point != null else Vector3.ZERO
	if id == 1:
		show_target(point != null, shown, kind)
	else:
		show_target.rpc_id(id, point != null, shown, kind)

func next_mission(id):
	var job = roster[id]["job"]
	roster[id]["stage"] = 0
	if job == "delivery":
		set_target(id, Vector3(-10, 0.5, 22), "box")
		tell(id, "استلم الطلب من قدام المطعم")
	elif job == "taxi":
		set_target(id, random_point(), "person")
		tell(id, "فيه زبون مستنيك")
	elif job == "doctor":
		set_target(id, random_point(), "person")
		tell(id, "فيه مريض محتاجك")
	elif job == "trash":
		set_target(id, random_point(), "bag")
		tell(id, "لم 3 أكياس زبالة")
	elif job == "fire":
		set_target(id, random_point(), "fire")
		tell(id, "حريقة! الحقها")
	elif job == "mechanic":
		set_target(id, random_point(), "car")
		tell(id, "فيه عربية عطلانة")
	else:
		set_target(id, random_point())
		tell(id, "روح للعلامة الصفرا")

func finish_stage(id):
	var p = roster[id]
	var job = p["job"]
	if job in ["delivery", "taxi", "doctor"] and p["stage"] == 0:
		p["stage"] = 1
		if job == "doctor":
			set_target(id, Vector3(30, 0.5, -31))
			tell(id, "ودي المريض المستشفى")
		else:
			set_target(id, random_point())
			tell(id, "وصله للعلامة")
		return
	if job == "trash" and p["stage"] < 3:
		p["stage"] += 1
		if p["stage"] < 3:
			set_target(id, random_point(), "bag")
		else:
			set_target(id, Vector3(-30, 0.5, -30))
			tell(id, "ارمي الأكياس في المقلب")
		return
	var level = 1 + int(p["xp"] / 5)
	var pay = PAY[job] + (level - 1) * 10
	p["xp"] += 1
	if p["clean"] < 20:
		pay = int(pay / 2)
		tell(id, "محتاج تستحمى، المرتب نص")
	p["money"] += pay
	p["energy"] = max(p["energy"] - 3, 0)
	tell(id, "كسبت " + str(pay))
	next_mission(id)
	sync_all()

func near(a, b):
	return Vector2(a.x - b.x, a.z - b.z).length() < 2.5

@rpc("any_peer", "call_local", "reliable")
func act(what):
	if not multiplayer.is_server():
		return
	var id = sender()
	if not roster.has(id):
		return
	var p = roster[id]
	if Time.get_ticks_msec() < p["jail_until"]:
		tell(id, "أنت في السجن")
		return
	if what in JOBS:
		p["job"] = what
		p["race"] = -1
		if what == "police":
			set_target(id, null)
			tell(id, "أنت شرطي. قرب من المخالف ودوس اقبض")
		else:
			next_mission(id)
	elif what == "race":
		p["job"] = ""
		p["race"] = 0
		set_target(id, RACE[0], "flag")
		tell(id, "السباق بدأ! 6 نقط")
	elif what.begins_with("gang:"):
		var choice = clamp(int(what.get_slice(":", 1)), 0, GANGS.size() - 1)
		if choice != p["gang"]:
			p["gang"] = choice
			p["rank"] = 0
	elif what.begins_with("do:"):
		var text = "* " + p["name"] + " " + ACTIONS[clamp(int(what.get_slice(":", 1)), 0, ACTIONS.size() - 1)]
		for other in roster:
			if roster[other]["pos"].distance_to(p["pos"]) < 15:
				tell(other, text)
	elif what == "fuel":
		if Vector2(p["pos"].x - STATION.x, p["pos"].z - STATION.z).length() > 7:
			tell(id, "روح محطة البنزين")
		elif p["money"] < 50:
			tell(id, "فلوسك مش كفاية")
		else:
			p["money"] -= 50
			if id == 1:
				refuel()
			else:
				refuel.rpc_id(id)
	elif what.begins_with("bank:"):
		bank_action(id, what.get_slice(":", 1))
	elif what.begins_with("call:"):
		call_service(id, what.get_slice(":", 1))
	elif what == "property":
		use_property(id)
	elif what == "punch":
		punch(id, 10)
	elif what == "use":
		use_place(id)
	elif what == "fish":
		go_fish(id)
	elif what == "ferris":
		buy_ride(id)
	elif what == "kick":
		punch(id, 15)
	elif what == "heal":
		heal(id)
	elif what == "promote":
		promote(id)
	elif what == "armor":
		if p["money"] >= 500:
			p["money"] -= 500
			p["armor"] = 100
		else:
			tell(id, "الدرع بـ500")
	elif what == "crash":
		hurt(id, 8)
	elif what.begins_with("car:") or what.begins_with("pet:") or what.begins_with("hat:"):
		var kind = what.get_slice(":", 0)
		var index = int(what.get_slice(":", 1))
		var table = {"car": CARS, "pet": PETS, "hat": HATS}[kind]
		if index < 0 or index >= table.size():
			return
		if p[kind] == index + 1:
			tell(id, "عندك ده بالفعل")
		elif p["money"] >= table[index][1]:
			p["money"] -= table[index][1]
			p[kind] = index + 1
			tell(id, "مبروك " + table[index][0])
		else:
			tell(id, "فلوسك مش كفاية")
	elif what.begins_with("food:"):
		var index = int(what.get_slice(":", 1))
		var at_food = Vector2(p["pos"].x + 10, p["pos"].z - 28).length() < 7 or Vector2(p["pos"].x + 30, p["pos"].z - 30).length() < 7
		if index < 0 or index >= FOODS.size():
			return
		if not at_food:
			tell(id, "روح المطعم أو السوبر ماركت")
		elif p["money"] >= FOODS[index][1]:
			p["money"] -= FOODS[index][1]
			p["food"] = min(p["food"] + FOODS[index][2], 100)
			tell(id, "بالهنا والشفا")
		else:
			tell(id, "فلوسك مش كفاية")
	elif what == "house" and not p["house"] and p["money"] >= 1000:
		p["money"] -= 1000
		p["house"] = true
	elif what == "eat" and p["house"] and Vector2(p["pos"].x - 30, p["pos"].z - 30).length() < 4.5:
		p["food"] = 100
		tell(id, "أكلت من تلاجة بيتك ببلاش")
	elif what == "eat" and p["money"] >= 20 and Vector2(p["pos"].x + 10, p["pos"].z - 28).length() < 7:
		p["money"] -= 20
		p["food"] = 100
		tell(id, "بالهنا والشفا")
	elif what == "arrest" and (p["job"] == "police" or p["gang"] == 4):
		arrest(id)
	else:
		tell(id, "مينفعش دلوقتي")
	sync_all()

func arrest(cop):
	for id in roster:
		if id != cop and roster[id]["job"] != "police" and roster[id]["pos"].distance_to(roster[cop]["pos"]) < 3:
			if Time.get_ticks_msec() < roster[id]["jail_until"]:
				continue
			roster[id]["jail_until"] = Time.get_ticks_msec() + 20000
			if id == 1:
				go_jail()
			else:
				go_jail.rpc_id(id)
			message.rpc(roster[cop]["name"] + " قبض على " + roster[id]["name"])
			return
	tell(cop, "مفيش حد قريب")

@rpc("any_peer", "call_local", "reliable")
func say(text):
	if not multiplayer.is_server():
		return
	var id = sender()
	if not roster.has(id):
		return
	var now = Time.get_ticks_msec()
	if now - last_chat.get(id, -1000) < 1000:
		return
	last_chat[id] = now
	var clean = str(text).replace("\n", " ").strip_edges().left(80)
	if (id == 1 or roster[id]["name"] in ADMINS) and (clean.begins_with("/طرد ") or clean.begins_with("/حظر ")):
		var other = find_id(clean.substr(5).strip_edges())
		if other > 1 and other != id:
			if clean.begins_with("/حظر "):
				bans.append(address(other))
				store()
			kick(other, "الأدمن طردك")
		else:
			tell(id, "مفيش لاعب بالاسم ده")
		return
	message.rpc(roster[id]["name"] + ": " + clean)

func kick(id, reason):
	kicked.rpc_id(id, reason)
	await get_tree().create_timer(0.5).timeout
	if multiplayer.multiplayer_peer is ENetMultiplayerPeer and id in multiplayer.get_peers():
		multiplayer.multiplayer_peer.disconnect_peer(id)

func on_left(id):
	if multiplayer.is_server() and roster.has(id):
		var gone = roster[id]["name"]
		roster.erase(id)
		sync_all()
		message.rpc(gone + " خرج")

# ---------- عند اللاعبين ----------

@rpc("authority", "reliable")
func entered():
	start_game()

@rpc("authority", "reliable")
func kicked(reason):
	leave(reason)

@rpc("authority", "call_local", "reliable")
func update_roster(public):
	var my_id = multiplayer.get_unique_id()
	if not multiplayer.is_server():
		roster = public
	for id in avatars.keys():
		if not public.has(id):
			avatars[id]["node"].queue_free()
			avatars[id]["dog"].queue_free()
			avatars.erase(id)
	var count = public.size()
	var richest = ""
	var best = -1
	for id in public:
		if public[id]["money"] > best:
			best = public[id]["money"]
			richest = public[id]["name"]
	for id in public:
		var p = public[id]
		var title = p["name"]
		if p["job"] != "":
			title += " - " + JOBS[p["job"]]
		if p["house"]:
			title += " (صاحب بيت)"
		if id == my_id:
			var car = "عربية " + CARS[p["car"] - 1][0] if p["car"] > 0 else "ماشي على رجلك"
			info.text = "%s\nالفلوس: %d  |  %s\nالأكل: %d%%  |  اللاعبين: %d" % [title, p["money"], car, p["food"], count]
			info.text += "\nالمستوى: %d  |  الأغنى: %s" % [1 + int(p["xp"] / 5), richest]
			info.text = "MIAMI RP\n" + info.text + "\n" + GANGS[p["gang"]][0]
			food_bar.value = p["food"]
			health_bar.value = p["hp"]
			needs_label.text = "مية %d%%  |  طاقة %d%%  |  نضافة %d%%" % [p["water"], p["energy"], p["clean"]]
			armor_bar.value = p["armor"]
			info.text += " - " + RANKS[p["rank"]] + "\nالبنك: " + str(p["bank"])
			money_label.text = "$ " + str(p["money"])
			hud.find_child("admin", true, false).visible = multiplayer.is_server()
			my_dog.visible = p["pet"] > 0
			dress_pet(my_dog, p["pet"])
			set_hat(my_person, p["hat"])
			paint_car(my_car, p["car"])
			continue
		if not avatars.has(id):
			var node = Node3D.new()
			node.position = Vector3(0, 1.1, 0)
			var person = make_person(Color.CORNFLOWER_BLUE)
			var ride = make_car(Color.GOLD)
			node.add_child(person)
			node.add_child(ride)
			var tag = add_label(node, "", Vector3(0, 1.9, 0))
			add_child(node)
			avatars[id] = {"node": node, "person": person, "car": ride, "label": tag, "goal": node.position, "dog": make_dog(), "dance": 0}
		avatars[id]["label"].text = title
		avatars[id]["label"].modulate = GANGS[p["gang"]][1]
		avatars[id]["dog"].visible = p["pet"] > 0
		dress_pet(avatars[id]["dog"], p["pet"])
		set_hat(avatars[id]["person"], p["hat"])
		paint_car(avatars[id]["car"], p["car"])

@rpc("authority", "call_local", "reliable")
func message(text):
	add_line(text)
	if text.begins_with("كسبت"):
		coin_sound.play()

func add_line(text):
	lines.append(text)
	if lines.size() > 6:
		lines.pop_front()
	log_box.text = "\n".join(lines)

@rpc("authority", "reliable")
func show_target(on, point, kind):
	target_mark.visible = on
	target_mark.position = Vector3(point.x, 5, point.z)
	target_mark.scale = Vector3(0.6, 1.5, 0.6)
	target_prop.visible = on
	target_prop.position = Vector3(point.x, 1.1, point.z)
	build_prop(kind if on else "")

@rpc("authority", "reliable")
func go_jail():
	jailed = 20.0
	riding = false
	me.position = JAIL

@rpc("any_peer", "unreliable_ordered")
func pos(point, angle, in_car, look, emote):
	var id = multiplayer.get_remote_sender_id()
	if avatars.has(id):
		var a = avatars[id]
		a["goal"] = point
		a["person"].rotation.y = angle
		a["car"].rotation.y = angle
		a["person"].visible = not in_car
		a["car"].visible = in_car
		paint_shirt(a["person"], look)
		a["dance"] = emote
	if multiplayer.is_server() and roster.has(id):
		roster[id]["pos"] = point

# ---------- الحركة ----------

func _unhandled_input(event):
	var half = get_viewport().get_visible_rect().size.x / 2
	if event is InputEventScreenTouch:
		if event.pressed:
			if event.position.x < half and finger == -1:
				finger = event.index
				start = event.position
			elif event.position.x >= half and look_finger == -1:
				look_finger = event.index
		elif event.index == finger:
			finger = -1
			move = Vector2.ZERO
		elif event.index == look_finger:
			look_finger = -1
	elif event is InputEventScreenDrag:
		if event.index == finger:
			move = ((event.position - start) / 100).limit_length(1)
		elif event.index == look_finger:
			cam_yaw -= event.relative.x * 0.006 * sensitivity
			cam_pitch = clamp(cam_pitch + event.relative.y * 0.004 * sensitivity, 0.08, 1.2)

func _physics_process(delta):
	if dedicated:
		server_tick(delta)
		return
	if not hud.visible:
		return
	if big_map.visible:
		big_map.queue_redraw()
	var my_id = multiplayer.get_unique_id()
	jailed = max(jailed - delta, 0.0)
	var speed = 6
	if riding:
		speed = CARS[roster[my_id]["car"] - 1][2] if roster.has(my_id) and roster[my_id]["car"] > 0 else 14
	elif roster.has(my_id) and roster[my_id].get("food", 100) == 0:
		speed = 3
	var dir = move.rotated(-cam_yaw) if jailed == 0 else Vector2.ZERO
	if riding and dir.length() > 0.1:
		fuel = max(fuel - delta * 0.8, 0.0)
	if riding and fuel == 0:
		speed = 3
	fuel_bar.value = fuel
	me.velocity.x = move_toward(me.velocity.x, dir.x * speed, 50 * delta)
	me.velocity.z = move_toward(me.velocity.z, dir.y * speed, 50 * delta)
	if riding:
		if jailed == 0:
			drive(delta, speed)
		else:
			car_speed = 0.0
	if running and not riding:
		me.velocity.x *= 1.08 if Vector2(me.velocity.x, me.velocity.z).length() < speed * 1.6 else 1.0
		me.velocity.z *= 1.08 if Vector2(me.velocity.x, me.velocity.z).length() < speed * 1.6 else 1.0
	camera.fov = lerp(camera.fov, 70.0 + min(Vector2(me.velocity.x, me.velocity.z).length(), 30.0) * 0.5, min(delta * 4, 1.0))
	me.velocity.y -= 10 * delta
	me.move_and_slide()
	if ride_time > 0:
		ride_time -= delta
		var turn = ferris.rotation.z
		me.position = ferris.position + Vector3(cos(turn), sin(turn), 0) * 10.0
		me.velocity = Vector3.ZERO
		if ride_time <= 0:
			me.position = Vector3(-100, 1.1, 27)
	crash_wait = max(crash_wait - delta, 0.0)
	if not riding and roster.has(my_id) and roster[my_id].get("energy", 100) == 0:
		me.velocity.x *= 0.5
		me.velocity.z *= 0.5
	if riding and me.is_on_wall():
		if abs(car_speed) > 12 and crash_wait == 0:
			crash_wait = 1.5
			act.rpc_id(1, "crash")
		car_speed *= 0.5
	speed_label.text = "%d كم/س" % int(abs(car_speed) * 5) if riding else ""
	ping_time = max(ping_time - delta, 0.0)
	var away = 2.0 if cam_far else 1.0
	var reach = 7.0 * away
	var offset = Vector3(0, sin(cam_pitch) * reach, cos(cam_pitch) * reach).rotated(Vector3.UP, cam_yaw)
	var head = me.position + Vector3(0, 1.4, 0)
	var goal = head + offset
	var ray = PhysicsRayQueryParameters3D.create(head, goal)
	ray.exclude = [me.get_rid()]
	var hit = get_world_3d().direct_space_state.intersect_ray(ray)
	if not hit.is_empty():
		goal = head.lerp(hit["position"], 0.9)
	camera.position = camera.position.lerp(goal, min(delta * 12, 1.0))
	camera.look_at(me.position + Vector3(0, 1.3, 0))
	if dir.length() > 0.1 and not riding:
		facing = lerp_angle(facing, atan2(dir.x, dir.y), min(delta * 12, 1.0))
	my_person.rotation.y = facing
	my_car.rotation.y = facing
	my_person.visible = not riding
	my_car.visible = riding
	animate(my_person, dir.length() > 0.1)
	if dir.length() > 0.1 or riding:
		dancing = false
	attack_time = max(attack_time - delta, 0.0)
	var emote = attack if attack_time > 0 else (1 if dancing else 0)
	pose(my_person, emote)
	# 15 مرة في الثانية بدل 60 عشان الشبكة تستحمل
	net_time += delta
	if net_time >= 0.066:
		net_time = 0.0
		pos.rpc(me.position, facing, riding, shirt, emote)
	if multiplayer.is_server():
		server_tick(delta)

func check_jobs():
	if roster.has(1):
		roster[1]["pos"] = me.position
	for id in roster:
		var p = roster[id]
		if Time.get_ticks_msec() < p["jail_until"]:
			continue
		if treasure != null and near(p["pos"], treasure):
			treasure = null
			p["money"] += 300
			show_treasure.rpc(false, Vector3.ZERO)
			message.rpc(p["name"] + " لقى الكنز")
			tell(id, "كسبت 300")
			sync_all()
		if p["target"] == null or not near(p["pos"], p["target"]):
			continue
		if p["race"] >= 0:
			p["race"] += 1
			if p["race"] >= RACE.size():
				p["race"] = -1
				p["money"] += 400
				set_target(id, null)
				message.rpc(p["name"] + " خلص السباق")
				tell(id, "كسبت 400")
				sync_all()
			else:
				set_target(id, RACE[p["race"]], "flag")
		else:
			finish_stage(id)

@rpc("authority", "call_local", "reliable")
func show_treasure(on, point):
	chest.visible = on
	chest.position = Vector3(point.x, 0, point.z)
	if on:
		add_line("ظهر كنز في المدينة! دور عليه في الخريطة")

func build_prop(kind):
	for child in target_prop.get_children():
		child.queue_free()
	if kind == "person":
		var person = make_person(Color.MEDIUM_PURPLE)
		target_prop.add_child(person)
	elif kind == "box":
		add_part(target_prop, Vector3(0, -0.6, 0), Vector3(1, 1, 1), Color.PERU)
	elif kind == "bag":
		add_shape(target_prop, ball(0.6), Vector3(0, -0.6, 0), Color(0.1, 0.1, 0.1))
	elif kind == "car":
		var car = make_car(Color.GRAY)
		car.visible = true
		target_prop.add_child(car)
	elif kind == "fire":
		for x in [-0.8, 0, 0.8]:
			var flame = wheel(0.6, 2.0)
			flame.top_radius = 0.0
			add_shape(target_prop, flame, Vector3(x, -0.1, 0), Color.ORANGE_RED)
	elif kind == "flag":
		add_part(target_prop, Vector3(0, 0.4, 0), Vector3(0.15, 3, 0.15), Color.WHITE)
		add_part(target_prop, Vector3(0.6, 1.5, 0), Vector3(1.2, 0.8, 0.1), Color.RED)

# ---------- البنك والمرتبات ----------

func near_point(id, points, reach):
	for i in points.size():
		var gap = roster[id]["pos"] - points[i]
		if Vector2(gap.x, gap.z).length() < reach:
			return i
	return -1

func bank_action(id, what):
	var p = roster[id]
	if near_point(id, ATMS, 4.0) < 0:
		tell(id, "روح لماكينة ATM (النقط الخضرا)")
		return
	if what == "dep":
		p["bank"] += p["money"]
		p["money"] = 0
	else:
		var amount = p["bank"] if what == "all" else min(int(what), p["bank"])
		p["bank"] -= amount
		p["money"] += amount
	tell(id, "رصيدك في البنك " + str(p["bank"]))

func pay_day():
	for id in roster:
		var p = roster[id]
		var total = 0
		if p["gang"] >= 4:
			total += 100 * (p["rank"] + 1)
		for i in BIZ.size():
			if biz.get(str(i), "") == p["name"]:
				total += BIZ[i][2]
		if total > 0:
			p["bank"] += total
			tell(id, "نزل في البنك " + str(total))
	sync_all()

# ---------- المشاريع والبيوت ----------

func use_property(id):
	var p = roster[id]
	var i = near_point(id, BIZ_AT, 6.0)
	if i >= 0:
		var owner_name = biz.get(str(i), "")
		if owner_name != "":
			tell(id, "المشروع ملك " + owner_name)
		elif p["money"] >= BIZ[i][1]:
			p["money"] -= BIZ[i][1]
			biz[str(i)] = p["name"]
			message.rpc(p["name"] + " اشترى " + BIZ[i][0])
		else:
			tell(id, "محتاج " + str(BIZ[i][1]))
	else:
		i = near_point(id, HOUSE_AT, 8.0)
		if i < 0:
			tell(id, "قرب من بيت أو مشروع")
			return
		var key = str(i)
		if not houses.has(key):
			if p["money"] < HOUSE_PRICE:
				tell(id, "البيت بـ" + str(HOUSE_PRICE))
				return
			p["money"] -= HOUSE_PRICE
			houses[key] = {"owner": p["name"], "locked": false}
			tell(id, "مبروك البيت")
		elif houses[key]["owner"] == p["name"]:
			houses[key]["locked"] = not houses[key]["locked"]
			tell(id, "قفلت الباب" if houses[key]["locked"] else "فتحت الباب")
		else:
			tell(id, "ده بيت " + houses[key]["owner"])
	store()
	world.rpc(biz, houses)

@rpc("authority", "call_local", "reliable")
func world(new_biz, new_houses):
	biz = new_biz
	houses = new_houses
	for i in BIZ.size():
		var owner_name = biz.get(str(i), "")
		var line = owner_name if owner_name != "" else "للبيع " + str(BIZ[i][1])
		biz_labels[i].text = BIZ[i][0] + "\n" + line
	for i in HOUSE_AT.size():
		var locked = false
		var line = "للبيع " + str(HOUSE_PRICE)
		if houses.has(str(i)):
			var home = houses[str(i)]
			line = "بيت " + home["owner"]
			locked = home["locked"]
			door_shapes[i].disabled = not locked or home["owner"] == my_name
		else:
			door_shapes[i].disabled = true
		door_meshes[i].visible = locked
		house_labels[i].text = line

func build_city_extras():
	for i in HOUSE_AT.size():
		var at = HOUSE_AT[i]
		build_room(at, Color.PEACH_PUFF, "", Color.ROYAL_BLUE)
		house_labels.append(add_label(self, "للبيع", at + Vector3(0, 4, -4.5)))
		var door = StaticBody3D.new()
		door.position = at + Vector3(0, 1.25, -4.5)
		var shape = CollisionShape3D.new()
		shape.shape = BoxShape3D.new()
		shape.shape.size = Vector3(3, 2.5, 0.3)
		shape.disabled = true
		door.add_child(shape)
		var panel = add_part(door, Vector3.ZERO, Vector3(3, 2.5, 0.3), Color.SADDLE_BROWN)
		panel.visible = false
		add_child(door)
		door_shapes.append(shape)
		door_meshes.append(panel)
	for i in BIZ_AT.size():
		var at = BIZ_AT[i]
		make_box(at + Vector3(0, 2, 2), Vector3(8, 4, 4), [Color.CORAL, Color.PLUM, Color.AQUAMARINE, Color.GOLD][i])
		add_part(self, at + Vector3(0, 3, -0.6), Vector3(8, 0.2, 1.4), Color.WHITE)
		biz_labels.append(add_label(self, BIZ[i][0], at + Vector3(0, 6, 0)))
	for at in ATMS:
		make_box(at + Vector3(0, 0.9, 0), Vector3(0.9, 1.8, 0.7), Color.DARK_GREEN)
		add_part(self, at + Vector3(0, 1.3, 0), Vector3(0.95, 0.5, 0.75), Color.AQUA)
		add_label(self, "ATM", at + Vector3(0, 2.6, 0))
	for at in PARKED:
		var car = make_car(Color.MEDIUM_TURQUOISE)
		car.visible = true
		car.position = at
		add_child(car)
		parked_cars.append(car)
	build_v24_props()

func build_v24_props():
	var tl_a = load("res://models/props/trafficlight_A.gltf")
	var tl_b = load("res://models/props/trafficlight_B.gltf")
	var tl_c = load("res://models/props/trafficlight_C.gltf")
	var hydrant = load("res://models/props/firehydrant.gltf")
	var dumpster = load("res://models/props/dumpster.gltf")
	var trash_a = load("res://models/props/trash_A.gltf")
	var trash_b = load("res://models/props/trash_B.gltf")
	var box_a = load("res://models/props/box_A.gltf")
	var box_b = load("res://models/props/box_B.gltf")
	var watertower = load("res://models/props/watertower.gltf")
	for ix in [-40, 0, 40]:
		for iz in [-40, 0, 40]:
			_place_prop(tl_a, Vector3(ix + 4.6, 0, iz + 4.6), 180.0, 2.6)
			_place_prop(tl_b, Vector3(ix - 4.6, 0, iz - 4.6), 0.0, 2.6)
			if ix == 0 or iz == 0:
				_place_prop(tl_c, Vector3(ix + 4.6, 0, iz - 4.6), -90.0, 2.6)
				_place_prop(hydrant, Vector3(ix - 4.9, 0, iz + 7.2), 0.0, 0.85)
	for spot in [[trash_a, Vector3(-5.2, 0, 14.5)], [trash_b, Vector3(5.2, 0, 14.5)], [trash_a, Vector3(-5.2, 0, -12.5)], [trash_b, Vector3(5.2, 0, -12.5)], [hydrant, Vector3(4.9, 0, 22.0)], [hydrant, Vector3(-4.9, 0, 22.0)], [hydrant, Vector3(25.0, 0, -12.0)]]:
		_place_prop(spot[0], spot[1], 0.0, 0.9)
	for spot in [[dumpster, Vector3(-14.2, 0, -14.5), 90.0, 1.85], [dumpster, Vector3(14.2, 0, -14.5), -90.0, 1.85], [dumpster, Vector3(-14.2, 0, 14.5), 90.0, 1.85], [box_a, Vector3(-7.2, 0, 26.2), 90.0, 0.95], [box_b, Vector3(-8.1, 0, 26.2), 90.0, 0.95], [box_a, Vector3(7.2, 0, 26.4), -90.0, 0.95], [box_b, Vector3(54.5, 0, 14.0), -90.0, 0.95]]:
		_place_prop(spot[0], spot[1], spot[2], spot[3])
	for roof in [Vector3(-10, 6.2, -28), Vector3(10, 6.2, -14), Vector3(-22, 6.2, -14), Vector3(22, 6.2, -28)]:
		_place_prop(watertower, roof, 20.0, 2.6)

func _place_prop(scene_res, pos: Vector3, yaw_deg: float, target_size: float):
	if scene_res == null:
		return
	var node = fit_model(scene_res, target_size)
	node.position = pos
	node.rotation_degrees = Vector3(0, yaw_deg, 0)
	add_child(node)

# ---------- الدم والخناق والفصايل ----------

func closest(id, reach):
	for other in roster:
		if other != id and roster[other]["pos"].distance_to(roster[id]["pos"]) < reach:
			return other
	return 0

func hurt(id, amount):
	var p = roster[id]
	var blocked = min(p["armor"], amount)
	p["armor"] -= blocked
	p["hp"] -= amount - blocked
	if p["hp"] <= 0:
		p["hp"] = 100
		p["money"] = max(p["money"] - 50, 0)
		if id == 1:
			respawn()
		else:
			respawn.rpc_id(id)
		message.rpc(p["name"] + " اتنقل المستشفى")
	sync_all()

@rpc("authority", "reliable")
func respawn():
	riding = false
	car_speed = 0.0
	me.position = Vector3(30, 1.1, -37)

func punch(id, power):
	var p = roster[id]
	var other = closest(id, 2.5)
	if other == 0 or Time.get_ticks_msec() < p["punch_at"]:
		return
	p["punch_at"] = Time.get_ticks_msec() + 1000
	tell(other, p["name"] + " ضربك")
	hurt(other, power)

func heal(id):
	var p = roster[id]
	var other = closest(id, 3.0)
	if p["gang"] != 5 and p["job"] != "doctor":
		tell(id, "لازم تكون إسعاف أو دكتور")
	elif other == 0:
		tell(id, "مفيش حد قريب")
	else:
		roster[other]["hp"] = 100
		tell(other, p["name"] + " عالجك")

func promote(id):
	var p = roster[id]
	var other = closest(id, 3.0)
	if p["rank"] < 3 or p["gang"] == 0:
		tell(id, "الترقية للقائد بس")
	elif other == 0 or roster[other]["gang"] != p["gang"]:
		tell(id, "مفيش عضو من فصيلك قريب")
	else:
		roster[other]["rank"] = min(roster[other]["rank"] + 1, 2)
		tell(other, "اترقيت: " + RANKS[roster[other]["rank"]])

func set_leader(id, on):
	if not multiplayer.is_server() or not roster.has(id):
		return
	if on:
		roster[id]["rank"] = 3
	else:
		roster[id]["rank"] = 0
		roster[id]["gang"] = 0
	sync_all()
	admin_panel.visible = false

# ---------- التليفون ----------

func call_service(id, kind):
	var caller = roster[id]
	var found = false
	for other in roster:
		var p = roster[other]
		var fits = false
		if kind == "taxi":
			fits = p["job"] == "taxi"
		elif kind == "amb":
			fits = p["gang"] == 5 or p["job"] == "doctor"
		else:
			fits = p["gang"] == 4 or p["job"] == "police"
		if fits and other != id:
			found = true
			tell(other, caller["name"] + " طالبك، شوف النقطة الحمرا")
			if other == 1:
				ping(caller["pos"])
			else:
				ping.rpc_id(other, caller["pos"])
	tell(id, "جاييلك" if found else "مفيش حد متاح")

@rpc("authority", "reliable")
func ping(point):
	ping_at = point
	ping_time = 30.0

@rpc("any_peer", "call_local", "reliable")
func sms(to, text):
	if not multiplayer.is_server():
		return
	var id = sender()
	if not roster.has(id) or not roster.has(to):
		return
	var clean = str(text).strip_edges().left(80)
	tell(to, "رسالة من " + roster[id]["name"] + ": " + clean)
	tell(id, "اتبعتت")

func send_sms(to):
	if chat_edit.text.strip_edges() == "":
		add_line("اكتب الرسالة تحت الأول")
		return
	sms.rpc_id(1, to, chat_edit.text)
	chat_edit.text = ""
	phone_panel.visible = false

func call_from_phone(kind):
	act.rpc_id(1, "call:" + kind)
	phone_panel.visible = false

func open_phone():
	for child in phone_panel.get_children():
		child.queue_free()
	var box = PanelContainer.new()
	phone_panel.add_child(box)
	var col = VBoxContainer.new()
	box.add_child(col)
	label_ui(col, "التليفون")
	button(col, "اطلب تاكسي", call_from_phone.bind("taxi"))
	button(col, "اطلب إسعاف", call_from_phone.bind("amb"))
	button(col, "اطلب شرطة", call_from_phone.bind("cop"))
	var names = {}
	for id in avatars:
		names[id] = avatars[id]["label"].text
	for id in names:
		button(col, "رسالة لـ " + names[id], send_sms.bind(id))
	button(col, "قفل", func(): phone_panel.visible = false)
	open_panel(phone_panel)

# ---------- الشكل الكرتوني والقتال والخريطة ----------

func limit_view(node):
	if node is MeshInstance3D:
		node.visibility_range_end = 170.0
	for child in node.get_children():
		limit_view(child)

# حدود سودا حوالين اللاعبين والعربيات
func outline(node):
	if edge_mat == null:
		edge_mat = StandardMaterial3D.new()
		edge_mat.albedo_color = Color.BLACK
		edge_mat.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
		edge_mat.cull_mode = BaseMaterial3D.CULL_FRONT
		edge_mat.grow = true
		edge_mat.grow_amount = 0.03
	if node is MeshInstance3D and node.material_override != null:
		node.material_override.next_pass = edge_mat
	for child in node.get_children():
		outline(child)

func round_button(parent, text, color, action):
	var b = button(parent, text, action)
	b.custom_minimum_size = Vector2(96, 96)
	var style = StyleBoxFlat.new()
	style.bg_color = color
	style.set_corner_radius_all(48)
	style.set_border_width_all(4)
	style.border_color = Color.WHITE
	for state in ["normal", "hover", "pressed"]:
		b.add_theme_stylebox_override(state, style)

func strike(kind, what):
	if riding or jailed > 0 or attack_time > 0:
		return
	attack = kind
	attack_time = 0.35
	dancing = false
	act.rpc_id(1, what)

func toggle_map():
	big_map.visible = not big_map.visible

func map_mark(at, color, text):
	var k = big_map.size.y / 420.0
	var point = big_map.size / 2 + Vector2(at.x, at.z) * k
	big_map.draw_circle(point, 7, color)
	if text != "":
		big_map.draw_string(ThemeDB.fallback_font, point + Vector2(9, 6), text, HORIZONTAL_ALIGNMENT_LEFT, -1, 18)

func draw_big_map():
	var k = big_map.size.y / 420.0
	var middle = big_map.size / 2
	big_map.draw_rect(Rect2(Vector2.ZERO, big_map.size), Color(0, 0, 0, 0.8))
	big_map.draw_rect(Rect2(middle - Vector2.ONE * 200 * k, Vector2.ONE * 400 * k), Color(0.15, 0.4, 0.18))
	for r in ROADS:
		big_map.draw_line(middle + Vector2(r, -200) * k, middle + Vector2(r, 200) * k, Color.GRAY, 4)
		big_map.draw_line(middle + Vector2(-200, r) * k, middle + Vector2(200, r) * k, Color.GRAY, 4)
	map_mark(Vector3(-10, 0, 28), Color.ORANGE, "المطعم")
	map_mark(STATION, Color.RED, "بنزين")
	map_mark(Vector3(30, 0, -30), Color.WHITE, "المستشفى")
	map_mark(JAIL, Color.BLACK, "السجن")
	map_mark(BIZ_AT[0], Color.AQUA, "المشاريع")
	map_mark(Vector3(100, 0, 20), Color.GREEN_YELLOW, "الملعب")
	map_mark(Vector3(-100, 0, 20), Color.VIOLET, "الملاهي")
	map_mark(Vector3(20, 0, 100), Color.DEEP_SKY_BLUE, "الشاطئ")
	map_mark(HOUSE_AT[0], Color.BEIGE, "البيوت")
	for at in ATMS:
		map_mark(at, Color.LIME_GREEN, "")
	if target_mark.visible:
		map_mark(target_mark.position, Color.YELLOW, "الهدف")
	for id in avatars:
		map_mark(avatars[id]["node"].position, Color.CORNFLOWER_BLUE, "")
	map_mark(me.position, Color.HOT_PINK, "أنت")

# ---------- الحياة اليومية ----------

func use_place(id):
	var p = roster[id]
	var at = p["pos"]
	var at_home = p["house"] and Vector2(at.x - 30, at.z - 30).length() < 5
	var i = near_point(id, HOUSE_AT, 5.0)
	if i >= 0 and houses.has(str(i)) and houses[str(i)]["owner"] == p["name"]:
		at_home = true
	if at_home:
		p["energy"] = 100
		p["clean"] = 100
		tell(id, "نمت واستحميت في بيتك")
	elif Vector2(at.x - 30, at.z + 30).length() < 6:
		if p["money"] < 50:
			tell(id, "المبيت في المستشفى بـ50")
		else:
			p["money"] -= 50
			p["energy"] = 100
			p["clean"] = 100
			p["hp"] = 100
			tell(id, "ارتحت في المستشفى")
	elif Vector2(at.x + 10, at.z - 28).length() < 7 or Vector2(at.x + 30, at.z - 30).length() < 7:
		if p["money"] < 5:
			tell(id, "المية بـ5")
		else:
			p["money"] -= 5
			p["water"] = 100
			tell(id, "شربت مية")
	else:
		tell(id, "تشرب في المطعم أو الماركت، وتنام في بيتك أو المستشفى")

# ---------- الخامات وشكل الواجهة ----------

# خشونة خفيفة على كل الأسطح بدل اللون السادة
func grain_texture():
	if grain == null:
		var noise = FastNoiseLite.new()
		noise.frequency = 0.08
		var ramp = Gradient.new()
		ramp.set_color(0, Color(0.72, 0.72, 0.72))
		ramp.set_color(1, Color.WHITE)
		grain = NoiseTexture2D.new()
		grain.width = 128
		grain.height = 128
		grain.seamless = true
		grain.noise = noise
		grain.color_ramp = ramp
	return grain

func shine(node, metal, rough):
	node.material_override.metallic = metal
	node.material_override.roughness = rough

func flat_box(color, border):
	var box = StyleBoxFlat.new()
	box.bg_color = color
	box.set_corner_radius_all(12)
	box.set_border_width_all(2)
	box.border_color = border
	box.set_content_margin_all(8)
	return box

func style_theme(theme):
	var dark = Color(0.07, 0.09, 0.13, 0.82)
	var edge = Color(1, 1, 1, 0.18)
	theme.set_stylebox("normal", "Button", flat_box(dark, edge))
	theme.set_stylebox("hover", "Button", flat_box(dark, edge))
	theme.set_stylebox("pressed", "Button", flat_box(Color(0.85, 0.2, 0.5, 0.95), Color.WHITE))
	theme.set_stylebox("focus", "Button", StyleBoxEmpty.new())
	theme.set_stylebox("normal", "LineEdit", flat_box(dark, edge))
	theme.set_stylebox("panel", "PanelContainer", flat_box(Color(0.05, 0.06, 0.09, 0.95), Color.HOT_PINK))
	theme.set_stylebox("background", "ProgressBar", flat_box(dark, edge))
	theme.set_color("font_outline_color", "Label", Color.BLACK)
	theme.set_constant("outline_size", "Label", 6)

func toggle_run():
	running = not running
	add_line("الجري شغال" if running else "مشي عادي")

# ---------- معالم المدينة ----------

func build_landmarks():
	build_pitch(Vector3(100, 0, 20))
	build_ferris(Vector3(-100, 0, 20))
	build_beach(Vector3(20, 0, 100))

func build_pitch(c):
	add_part(self, c + Vector3(0, 0.06, 0), Vector3(30, 0.05, 22), Color.FOREST_GREEN)
	add_part(self, c + Vector3(0, 0.1, 0), Vector3(0.3, 0.02, 22), Color.WHITE)
	for side in [-1, 1]:
		add_part(self, c + Vector3(0, 0.1, side * 11), Vector3(30, 0.02, 0.3), Color.WHITE)
		add_part(self, c + Vector3(side * 15, 0.1, 0), Vector3(0.3, 0.02, 22), Color.WHITE)
		for post in [-3, 3]:
			add_part(self, c + Vector3(side * 14.5, 1.2, post), Vector3(0.2, 2.4, 0.2), Color.WHITE)
		add_part(self, c + Vector3(side * 14.5, 2.4, 0), Vector3(0.2, 0.2, 6.2), Color.WHITE)
	ball_node = add_shape(self, ball(0.5), c + Vector3(0, 0.55, 0), Color.WHITE)
	add_label(self, "ملعب ميامي", c + Vector3(0, 6, 0))

func build_ferris(c):
	for x in [-3.0, 3.0]:
		var leg = add_part(self, c + Vector3(x, 6, 1.2), Vector3(0.6, 13, 0.6), Color.LIGHT_GRAY)
		leg.rotation.z = x / 13.0
	ferris = Node3D.new()
	ferris.position = c + Vector3(0, 12, 0)
	add_child(ferris)
	var paints = [Color.RED, Color.GOLD, Color.DEEP_SKY_BLUE, Color.HOT_PINK]
	for i in 12:
		var angle = i * TAU / 12
		var spoke = add_part(ferris, Vector3(cos(angle), sin(angle), 0) * 5.0, Vector3(10, 0.2, 0.2), Color.WHITE)
		spoke.rotation.z = angle
		add_part(ferris, Vector3(cos(angle), sin(angle), 0) * 10.0, Vector3(1.8, 1.6, 1.8), paints[i % 4])
	add_label(self, "ملاهي ميامي", c + Vector3(0, 25, 0))

func build_beach(c):
	add_part(self, c + Vector3(0, 0.05, 0), Vector3(32, 0.05, 32), Color.NAVAJO_WHITE)
	var water = add_part(self, c + Vector3(0, 0.1, 6), Vector3(32, 0.05, 18), Color.DARK_TURQUOISE)
	shine(water, 0.4, 0.05)
	for x in [-12, -4, 4, 12]:
		add_part(self, c + Vector3(x, 1, -8), Vector3(0.15, 2, 0.15), Color.WHITE)
		add_shape(self, wheel(1.8, 0.25), c + Vector3(x, 2.1, -8), Color.CORAL)
		add_part(self, c + Vector3(x, 0.3, -5.5), Vector3(1, 0.3, 2.2), Color.ROYAL_BLUE)
	for x in [-15, 15]:
		build_palm(c + Vector3(x, 0, -13))
	add_label(self, "شاطئ ميامي", c + Vector3(0, 6, 0))

# ---------- الكورة والصيد والملاهي ----------

# السيرفر بس هو اللي بيحرك الكورة ويبعت مكانها
func move_ball(delta):
	var at = ball_node.position
	for id in roster:
		var gap = at - roster[id]["pos"]
		if Vector2(gap.x, gap.z).length() < 1.4 and abs(gap.y) < 2:
			var push = Vector3(gap.x, 0, gap.z).normalized()
			ball_speed = push * 14.0
	at += ball_speed * delta
	ball_speed = ball_speed.move_toward(Vector3.ZERO, 7.0 * delta)
	if abs(at.x - 100) > 14.3 and abs(at.z - 20) < 3:
		var side = "اليمين" if at.x > 100 else "الشمال"
		message.rpc("جووون! في مرمى " + side)
		at = Vector3(100, 0.55, 20)
		ball_speed = Vector3.ZERO
	if abs(at.x - 100) > 14.5:
		ball_speed.x = -ball_speed.x
		at.x = clamp(at.x, 85.5, 114.5)
	if abs(at.z - 20) > 10.5:
		ball_speed.z = -ball_speed.z
		at.z = clamp(at.z, 9.5, 30.5)
	ball_node.position = at
	ball_wait += delta
	if ball_wait >= 0.066:
		ball_wait = 0.0
		ball_at.rpc(at)

@rpc("authority", "unreliable_ordered")
func ball_at(point):
	ball_node.position = point

func go_fish(id):
	var p = roster[id]
	var at = p["pos"]
	if abs(at.x - 20) > 17 or abs(at.z - 106) > 11:
		tell(id, "الصيد عند مية الشاطئ")
	elif Time.get_ticks_msec() < p["fish_at"]:
		tell(id, "استنى السنارة")
	else:
		p["fish_at"] = Time.get_ticks_msec() + 6000
		var prize = [0, 10, 25, 40, 60, 150].pick_random()
		p["money"] += prize
		tell(id, "السمكة اتباعت بـ" + str(prize) if prize > 0 else "مفيش سمك المرة دي")

func buy_ride(id):
	var p = roster[id]
	if Vector2(p["pos"].x + 100, p["pos"].z - 20).length() > 10:
		tell(id, "روح الملاهي الأول")
	elif p["money"] < 30:
		tell(id, "التذكرة بـ30")
	else:
		p["money"] -= 30
		if id == 1:
			start_ride()
		else:
			start_ride.rpc_id(id)

@rpc("authority", "reliable")
func start_ride():
	riding = false
	car_speed = 0.0
	ride_time = 20.0

# ---------- السيرفر المستقل ----------

func server_tick(delta):
	check_jobs()
	treasure_time += delta
	move_ball(delta)
	pay_time += delta
	if pay_time >= 60:
		pay_time = 0.0
		pay_day()
	if treasure == null and treasure_time >= 60:
		treasure_time = 0.0
		treasure = random_point()
		show_treasure.rpc(true, treasure)
	hunger_time += delta
	if hunger_time >= 5:
		hunger_time = 0.0
		for id in roster:
			roster[id]["food"] = max(roster[id]["food"] - 2, 0)
			roster[id]["water"] = max(roster[id]["water"] - 2, 0)
			roster[id]["energy"] = max(roster[id]["energy"] - 1, 0)
			roster[id]["clean"] = max(roster[id]["clean"] - 1, 0)
			if roster[id]["food"] == 0 or roster[id]["water"] == 0:
				hurt(id, 3)
		sync_all()

func start_dedicated():
	var peer = ENetMultiplayerPeer.new()
	if peer.create_server(PORT, 64) != OK:
		print("Could not open port ", PORT)
		get_tree().quit(1)
		return
	multiplayer.multiplayer_peer = peer
	load_save()
	dedicated = true
	menu.visible = false
	print("Miami RP server running on UDP port ", PORT)

# ---------- الإعدادات ----------

func toggle_graphics():
	low_graphics = not low_graphics
	sun.shadow_enabled = not low_graphics
	sky.fog_enabled = not low_graphics
	for person in walkers:
		person.visible = not low_graphics
	add_line("جرافيك خفيف" if low_graphics else "جرافيك عالي")

func change_sensitivity():
	sensitivity += 0.5
	if sensitivity > 2.0:
		sensitivity = 0.5
	add_line("حساسية الكاميرا " + str(sensitivity))

# ---------- ترتيب الشاشة ----------

# يثبت عنصر في ركن: يمين الشاشة لو x بالسالب
func place(node, x, y, width, height):
	var side_anchor = 1.0 if x < 0 else 0.0
	node.anchor_left = side_anchor
	node.anchor_right = side_anchor
	node.anchor_top = 0.0
	node.anchor_bottom = 0.0
	node.offset_left = x
	node.offset_right = x + width
	node.offset_top = y
	node.offset_bottom = y + height

func arrange_hud():
	# الشمال: الخريطة وتحتها الاحتياجات
	place(minimap, 14, 10, 220, 220)
	place(food_bar, 24, 244, 200, 20)
	place(fuel_bar, 24, 270, 200, 20)
	place(needs_label, 14, 296, 330, 28)
	place(speed_label, 24, 330, 200, 30)
	needs_label.add_theme_font_size_override("font_size", 16)
	# اليمين: الفلوس والدم والدرع
	place(money_label, -270, 62, 180, 44)
	place(clock_label, -84, 72, 80, 30)
	place(health_bar, -270, 110, 250, 18)
	place(armor_bar, -270, 134, 250, 18)
	place(info, -270, 160, 260, 180)
	info.add_theme_font_size_override("font_size", 15)
	# الشات فوق جنب الخريطة
	place(log_box, 250, 8, 420, 170)
	log_box.add_theme_font_size_override("font_size", 17)
	log_box.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
