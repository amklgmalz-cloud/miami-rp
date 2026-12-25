extends Control

## Minimal landscape HUD connecting live character stats to the 3D Downtown block.

@onready var cash_label: Label = $TopBar/CashLabel
@onready var bank_label: Label = $TopBar/BankLabel
@onready var district_label: Label = $TopBar/DistrictLabel
@onready var players_label: Label = $TopBar/PlayersLabel

var _nearby_count: int = 0

func _ready() -> void:
	refresh_from_session()
	WorldClient.world_snapshot.connect(func(_s, nearby):
		_nearby_count = nearby.size()
		_update_players()
	)
	WorldClient.player_joined.connect(func(_p):
		_nearby_count += 1
		_update_players()
	)
	WorldClient.player_left.connect(func(_id, _r):
		_nearby_count = maxi(0, _nearby_count - 1)
		_update_players()
	)

func refresh_from_session() -> void:
	var ch: Dictionary = SessionManager.active_character
	cash_label.text = "Cash: $%d" % int(ch.get("cash", 0))
	bank_label.text = "Bank: $%d" % int(ch.get("bank_balance", 0))
	district_label.text = "District: %s" % str(ch.get("district", "downtown")).to_upper()
	_update_players()

func _update_players() -> void:
	players_label.text = "Nearby: %d" % _nearby_count
