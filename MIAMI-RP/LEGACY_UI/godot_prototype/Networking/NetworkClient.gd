extends Node

## REST API Client wired to MIAMI-RP/SERVER.
## Dedicated real-time multiplayer (ENet / UDP) will be implemented in Phase 7 & 8.

signal api_response(endpoint: String, status_code: int, payload: Dictionary)
signal api_error(endpoint: String, message: String)

var api_base_url: String = GameConfig.DEFAULT_API_BASE_URL

func request_json(method: int, endpoint: String, body: Dictionary = {}) -> void:
	var http := HTTPRequest.new()
	add_child(http)
	http.request_completed.connect(func(result: int, code: int, _headers: PackedStringArray, raw: PackedByteArray):
		http.queue_free()
		if result != HTTPRequest.RESULT_SUCCESS:
			api_error.emit(endpoint, "Network error code: %d" % result)
			return
		var text := raw.get_string_from_utf8()
		var parsed = JSON.parse_string(text)
		var dict: Dictionary = parsed if typeof(parsed) == TYPE_DICTIONARY else {"raw": text}
		api_response.emit(endpoint, code, dict)
	)
	var url := api_base_url.trim_suffix("/") + endpoint
	var payload := "" if body.is_empty() else JSON.stringify(body)
	var err := http.request(url, SessionManager.get_auth_headers(), method, payload)
	if err != OK:
		http.queue_free()
		api_error.emit(endpoint, "Failed to initiate request: %d" % err)

func check_health() -> void:
	request_json(HTTPClient.METHOD_GET, "/api/health")

func login(username: String, password: String) -> void:
	request_json(HTTPClient.METHOD_POST, "/api/auth/login", {
		"username": username,
		"password": password,
	})

func register(username: String, email: String, password: String) -> void:
	request_json(HTTPClient.METHOD_POST, "/api/auth/register", {
		"username": username,
		"email": email,
		"password": password,
	})

func check_version(build_number: int) -> void:
	request_json(HTTPClient.METHOD_GET, "/api/version/check?build=%d" % build_number)

func get_shop_catalog() -> void:
	request_json(HTTPClient.METHOD_GET, "/api/shop/items")

func get_inventory(character_id: int) -> void:
	request_json(HTTPClient.METHOD_GET, "/api/inventory?characterId=%d" % character_id)

func buy_item(character_id: int, item_id: String, quantity: int = 1, idempotency_key: String = "") -> void:
	request_json(HTTPClient.METHOD_POST, "/api/shop/buy", {
		"characterId": character_id,
		"itemId": item_id,
		"quantity": quantity,
		"idempotencyKey": idempotency_key,
	})

func use_item(character_id: int, item_id: String) -> void:
	request_json(HTTPClient.METHOD_POST, "/api/inventory/use", {
		"characterId": character_id,
		"itemId": item_id,
	})

func list_properties(district: String = "", for_sale_only: bool = false) -> void:
	var query := "?forSale=%d" % (1 if for_sale_only else 0)
	if not district.is_empty():
		query += "&district=" + district.uri_encode()
	request_json(HTTPClient.METHOD_GET, "/api/properties" + query)

func buy_property(character_id: int, property_id: int, payment_pool: String = "bank", idempotency_key: String = "") -> void:
	request_json(HTTPClient.METHOD_POST, "/api/properties/buy", {
		"characterId": character_id,
		"propertyId": property_id,
		"paymentPool": payment_pool,
		"idempotencyKey": idempotency_key,
	})

func list_fines(character_id: int) -> void:
	request_json(HTTPClient.METHOD_GET, "/api/police/fines?characterId=%d" % character_id)

func pay_fine(character_id: int, fine_id: int, payment_pool: String = "cash", idempotency_key: String = "") -> void:
	request_json(HTTPClient.METHOD_POST, "/api/police/fines/pay", {
		"characterId": character_id,
		"fineId": fine_id,
		"paymentPool": payment_pool,
		"idempotencyKey": idempotency_key,
	})

func revive_at_hospital(character_id: int, idempotency_key: String = "") -> void:
	request_json(HTTPClient.METHOD_POST, "/api/medical/revive", {
		"characterId": character_id,
		"idempotencyKey": idempotency_key,
	})

func submit_report(reporter_character_id: int, category: String, details: String, target_character_id: int = 0) -> void:
	var body := {
		"reporterCharacterId": reporter_character_id,
		"category": category,
		"details": details,
	}
	if target_character_id > 0:
		body["targetCharacterId"] = target_character_id
	request_json(HTTPClient.METHOD_POST, "/api/reports", body)

