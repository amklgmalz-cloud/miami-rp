extends Control

@onready var status_label: Label = $CenterBox/StatusLabel

func _ready() -> void:
	NetworkClient.api_response.connect(_on_api_response)
	NetworkClient.api_error.connect(_on_api_error)
	status_label.text = "Connecting to MIAMI RP server..."
	NetworkClient.check_health()

func _on_api_response(endpoint: String, status_code: int, payload: Dictionary) -> void:
	if endpoint != "/api/health":
		return
	if status_code == 200 and payload.get("ok", false):
		status_label.text = "Connected (v%s)" % str(payload.get("latestVersion", GameConfig.CLIENT_VERSION))
		await get_tree().create_timer(0.5).timeout
		get_tree().change_scene_to_file("res://UI/LoginScreen.tscn")
	else:
		status_label.text = "Server unavailable (%d)" % status_code

func _on_api_error(endpoint: String, message: String) -> void:
	if endpoint == "/api/health":
		status_label.text = "Offline: " + message
