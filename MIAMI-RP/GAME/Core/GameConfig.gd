extends Node

## Central configuration for MIAMI RP MOBILE (Godot 4.3+)
## Keep secrets and admin keys strictly outside the client APK.

const GAME_NAME := "MIAMI RP"
const CLIENT_VERSION := "0.1.0-alpha"
const CLIENT_BUILD_NUMBER := 1
const PROTOCOL_VERSION := 1

## Replace with your deployed HTTPS backend API domain (VPS / reverse proxy)
const DEFAULT_API_BASE_URL := "http://127.0.0.1:8080"
const DEFAULT_GAME_SERVER_HOST := "127.0.0.1"
const DEFAULT_GAME_SERVER_PORT := 7777

const DISTRICTS: Array[String] = [
	"downtown",
	"residential",
	"industrial",
	"commercial",
	"beach",
	"airport",
	"port",
	"government",
	"police",
	"medical",
]

const CHUNK_SIZE_METERS := 128.0
const INTEREST_RADIUS_METERS := 250.0
