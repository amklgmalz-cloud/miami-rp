extends Control

@onready var username_input: LineEdit = $Panel/UsernameInput
@onready var email_input: LineEdit = $Panel/EmailInput
@onready var password_input: LineEdit = $Panel/PasswordInput
@onready var login_button: Button = $Panel/LoginButton
@onready var register_button: Button = $Panel/RegisterButton
@onready var message_label: Label = $Panel/MessageLabel

func _ready() -> void:
	login_button.pressed.connect(_on_login_pressed)
	register_button.pressed.connect(_on_register_pressed)
	NetworkClient.api_response.connect(_on_api_response)
	NetworkClient.api_error.connect(_on_api_error)

func _on_login_pressed() -> void:
	message_label.text = "Signing in..."
	NetworkClient.login(username_input.text.strip_edges(), password_input.text)

func _on_register_pressed() -> void:
	message_label.text = "Creating account..."
	NetworkClient.register(username_input.text.strip_edges(), email_input.text.strip_edges(), password_input.text)

func _on_api_response(endpoint: String, status_code: int, payload: Dictionary) -> void:
	if endpoint != "/api/auth/login" and endpoint != "/api/auth/register":
		return
	if status_code == 200 or status_code == 201:
		SessionManager.set_session(str(payload.get("token", "")), payload.get("user", {}))
		get_tree().change_scene_to_file("res://UI/CharacterSelectScreen.tscn")
	else:
		message_label.text = str(payload.get("error", "Authentication failed (%d)" % status_code))

func _on_api_error(endpoint: String, message: String) -> void:
	if endpoint == "/api/auth/login" or endpoint == "/api/auth/register":
		message_label.text = message
