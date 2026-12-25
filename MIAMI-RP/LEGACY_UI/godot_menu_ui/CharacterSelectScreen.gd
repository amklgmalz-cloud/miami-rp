extends Control

@onready var character_list: ItemList = $Panel/CharacterList
@onready var enter_button: Button = $Panel/EnterWorldButton
@onready var first_input: LineEdit = $Panel/FirstNameInput
@onready var last_input: LineEdit = $Panel/LastNameInput
@onready var create_button: Button = $Panel/CreateButton
@onready var status_label: Label = $Panel/StatusLabel

var _characters: Array = []

func _ready() -> void:
	enter_button.pressed.connect(_on_enter_pressed)
	create_button.pressed.connect(_on_create_pressed)
	NetworkClient.api_response.connect(_on_api_response)
	WorldClient.world_snapshot.connect(_on_world_snapshot)
	WorldClient.server_error.connect(_on_world_error)
	NetworkClient.request_json(HTTPClient.METHOD_GET, "/api/characters")

func _on_create_pressed() -> void:
	status_label.text = "Creating character..."
	NetworkClient.request_json(HTTPClient.METHOD_POST, "/api/characters", {
		"firstName": first_input.text.strip_edges(),
		"lastName": last_input.text.strip_edges(),
		"gender": "male",
	})

func _on_enter_pressed() -> void:
	var selected := character_list.get_selected_items()
	if selected.is_empty():
		status_label.text = "Select a character first."
		return
	var ch: Dictionary = _characters[selected[0]]
	SessionManager.set_active_character(ch)
	var ws_url := GameConfig.DEFAULT_API_BASE_URL.replace("https://", "wss://").replace("http://", "ws://").trim_suffix("/") + "/ws"
	status_label.text = "Connecting to world..."
	WorldClient.connect_to_world(ws_url, int(ch.get("id", -1)))

func _on_api_response(endpoint: String, status_code: int, payload: Dictionary) -> void:
	if endpoint == "/api/characters" and status_code == 200:
		_characters = payload.get("characters", [])
		character_list.clear()
		for ch in _characters:
			character_list.add_item("%s  ($%d | Bank: $%d)" % [
				str(ch.get("full_name", "")),
				int(ch.get("cash", 0)),
				int(ch.get("bank_balance", 0)),
			])
		if not _characters.is_empty():
			character_list.select(0)
	elif endpoint == "/api/characters" and status_code == 201:
		status_label.text = "Character created!"
		NetworkClient.request_json(HTTPClient.METHOD_GET, "/api/characters")
	elif endpoint == "/api/characters":
		status_label.text = str(payload.get("error", "Error %d" % status_code))

func _on_world_snapshot(self_player: Dictionary, nearby_players: Array) -> void:
	status_label.text = "Online as %s | Nearby: %d — Loading Downtown..." % [
		str(self_player.get("name", "")),
		nearby_players.size(),
	]
	get_tree().change_scene_to_file("res://World/DowntownBlock.tscn")

func _on_world_error(code: String, message: String) -> void:
	status_label.text = "World error [%s]: %s" % [code, message]
