extends Node

## Real-time multiplayer WebSocket client matching MIAMI-RP/SERVER/World/worldServer.js

signal connected()
signal disconnected()
signal world_snapshot(self_player: Dictionary, nearby_players: Array)
signal player_joined(player: Dictionary)
signal player_moved(state: Dictionary)
signal player_left(character_id: int, reason: String)
signal position_corrected(state: Dictionary)
signal local_chat_received(sender: String, text: String, ts: int)
signal server_error(code: String, message: String)

var _peer: WebSocketPeer = WebSocketPeer.new()
var _is_open: bool = false
var _pending_character_id: int = -1
var _auth_sent: bool = false

func connect_to_world(ws_url: String, character_id: int) -> Error:
	_pending_character_id = character_id
	_auth_sent = false
	_peer = WebSocketPeer.new()
	return _peer.connect_to_url(ws_url)

func disconnect_from_world() -> void:
	if _peer.get_ready_state() == WebSocketPeer.STATE_OPEN:
		_peer.close()
	_is_open = false
	_auth_sent = false

func _process(_delta: float) -> void:
	_peer.poll()
	var state := _peer.get_ready_state()
	if state == WebSocketPeer.STATE_OPEN:
		if not _is_open:
			_is_open = true
			connected.emit()
		if not _auth_sent and SessionManager.is_authenticated() and _pending_character_id > 0:
			_auth_sent = true
			_send_json({
				"type": "auth",
				"token": SessionManager.access_token,
				"characterId": _pending_character_id,
			})
		while _peer.get_available_packet_count() > 0:
			var raw := _peer.get_packet().get_string_from_utf8()
			_handle_packet(raw)
	elif state == WebSocketPeer.STATE_CLOSED and _is_open:
		_is_open = false
		_auth_sent = false
		disconnected.emit()

func send_move(pos: Vector3, rot_y: float, anim: String = "idle") -> void:
	if not _is_open or not _auth_sent:
		return
	_send_json({
		"type": "move",
		"x": pos.x,
		"y": pos.y,
		"z": pos.z,
		"rotY": rot_y,
		"anim": anim,
	})

func send_chat(text: String) -> void:
	if not _is_open or not _auth_sent:
		return
	_send_json({"type": "chat", "text": text})

func _send_json(obj: Dictionary) -> void:
	_peer.send_text(JSON.stringify(obj))

func _handle_packet(raw: String) -> void:
	var parsed = JSON.parse_string(raw)
	if typeof(parsed) != TYPE_DICTIONARY:
		return
	match str(parsed.get("type", "")):
		"world_snapshot":
			world_snapshot.emit(parsed.get("self", {}), parsed.get("players", []))
		"player_join":
			player_joined.emit(parsed.get("player", {}))
		"player_move":
			player_moved.emit(parsed)
		"player_leave":
			player_left.emit(int(parsed.get("characterId", -1)), str(parsed.get("reason", "")))
		"position_correction":
			position_corrected.emit(parsed)
		"chat_local":
			local_chat_received.emit(str(parsed.get("sender", "")), str(parsed.get("text", "")), int(parsed.get("ts", 0)))
		"error":
			server_error.emit(str(parsed.get("code", "")), str(parsed.get("message", "")))
