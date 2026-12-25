extends Node

## Holds authenticated player session state in memory during runtime.
## Persist tokens only using platform-secure storage on Android in Phase 9.

signal session_changed(is_authenticated: bool)

var access_token: String = ""
var current_user: Dictionary = {}
var active_character: Dictionary = {}

func is_authenticated() -> bool:
	return not access_token.is_empty()

func set_session(token: String, user: Dictionary) -> void:
	access_token = token
	current_user = user.duplicate(true)
	session_changed.emit(true)

func set_active_character(character: Dictionary) -> void:
	active_character = character.duplicate(true)

func clear_session() -> void:
	access_token = ""
	current_user.clear()
	active_character.clear()
	session_changed.emit(false)

func get_auth_headers() -> PackedStringArray:
	var headers := PackedStringArray(["Content-Type: application/json"])
	if is_authenticated():
		headers.append("Authorization: Bearer " + access_token)
	return headers
