package com.example.data

import android.content.Context
import org.json.JSONObject

data class DistrictInfo(
    val code: String,
    val nameAr: String,
    val nameEn: String,
    val x: Float,
    val z: Float,
    val colorHex: String,
)

data class FactionInfo(
    val code: String,
    val nameAr: String,
    val nameEn: String,
    val type: String,
)

data class JobInfo(
    val code: String,
    val nameAr: String,
    val nameEn: String,
    val salary: Int,
    val minLevel: Int,
    val district: String,
)

data class VehicleSpec(
    val modelCode: String,
    val category: String,
    val nameAr: String,
    val nameEn: String,
    val price: Int,
    val fuelRate: Int,
)

data class PropertySpec(
    val code: String,
    val type: String,
    val district: String,
    val price: Int,
    val rent: Int,
    val x: Float,
    val z: Float,
)

data class ShopItemSpec(
    val id: String,
    val nameAr: String,
    val nameEn: String,
    val category: String,
    val price: Int,
    val weightKg: Double,
)

data class MiamiRpCatalog(
    val gameName: String = "MIAMI RP",
    val version: String = "0.5.0-alpha",
    val startingCash: Int = 1500,
    val startingBank: Int = 5000,
    val maxCarryWeightKg: Double = 30.0,
    val districts: List<DistrictInfo> = emptyList(),
    val factions: List<FactionInfo> = emptyList(),
    val jobs: List<JobInfo> = emptyList(),
    val vehicles: List<VehicleSpec> = emptyList(),
    val properties: List<PropertySpec> = emptyList(),
    val shopItems: List<ShopItemSpec> = emptyList(),
) {
    fun nearestDistrict(x: Float, z: Float): DistrictInfo? {
        return districts.minByOrNull { d ->
            val dx = x - d.x
            val dz = z - d.z
            dx * dx + dz * dz
        }
    }
}

object MiamiRpCatalogLoader {
    private const val ASSET_PATH = "miami_rp/game_data.json"

    fun load(context: Context): MiamiRpCatalog {
        return try {
            val raw = context.assets.open(ASSET_PATH).bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseJson(raw)
        } catch (_: Exception) {
            MiamiRpCatalog()
        }
    }

    fun parseJson(raw: String): MiamiRpCatalog {
        val root = JSONObject(raw)
        val districtsArr = root.optJSONArray("districts")
        val districts = buildList {
            if (districtsArr != null) {
                for (i in 0 until districtsArr.length()) {
                    val o = districtsArr.getJSONObject(i)
                    add(
                        DistrictInfo(
                            code = o.getString("code"),
                            nameAr = o.getString("nameAr"),
                            nameEn = o.getString("nameEn"),
                            x = o.getDouble("x").toFloat(),
                            z = o.getDouble("z").toFloat(),
                            colorHex = o.optString("color", "#00D2FF"),
                        ),
                    )
                }
            }
        }
        val factionsArr = root.optJSONArray("factions")
        val factions = buildList {
            if (factionsArr != null) {
                for (i in 0 until factionsArr.length()) {
                    val o = factionsArr.getJSONObject(i)
                    add(
                        FactionInfo(
                            code = o.getString("code"),
                            nameAr = o.getString("nameAr"),
                            nameEn = o.getString("nameEn"),
                            type = o.getString("type"),
                        ),
                    )
                }
            }
        }
        val jobsArr = root.optJSONArray("jobs")
        val jobs = buildList {
            if (jobsArr != null) {
                for (i in 0 until jobsArr.length()) {
                    val o = jobsArr.getJSONObject(i)
                    add(
                        JobInfo(
                            code = o.getString("code"),
                            nameAr = o.getString("nameAr"),
                            nameEn = o.getString("nameEn"),
                            salary = o.getInt("salary"),
                            minLevel = o.getInt("minLevel"),
                            district = o.getString("district"),
                        ),
                    )
                }
            }
        }
        val vehiclesArr = root.optJSONArray("vehicles")
        val vehicles = buildList {
            if (vehiclesArr != null) {
                for (i in 0 until vehiclesArr.length()) {
                    val o = vehiclesArr.getJSONObject(i)
                    add(
                        VehicleSpec(
                            modelCode = o.getString("modelCode"),
                            category = o.getString("category"),
                            nameAr = o.getString("nameAr"),
                            nameEn = o.getString("nameEn"),
                            price = o.getInt("price"),
                            fuelRate = o.getInt("fuelRate"),
                        ),
                    )
                }
            }
        }
        val propsArr = root.optJSONArray("properties")
        val properties = buildList {
            if (propsArr != null) {
                for (i in 0 until propsArr.length()) {
                    val o = propsArr.getJSONObject(i)
                    add(
                        PropertySpec(
                            code = o.getString("code"),
                            type = o.getString("type"),
                            district = o.getString("district"),
                            price = o.getInt("price"),
                            rent = o.getInt("rent"),
                            x = o.getDouble("x").toFloat(),
                            z = o.getDouble("z").toFloat(),
                        ),
                    )
                }
            }
        }
        val itemsArr = root.optJSONArray("shopItems")
        val shopItems = buildList {
            if (itemsArr != null) {
                for (i in 0 until itemsArr.length()) {
                    val o = itemsArr.getJSONObject(i)
                    add(
                        ShopItemSpec(
                            id = o.getString("id"),
                            nameAr = o.getString("nameAr"),
                            nameEn = o.getString("nameEn"),
                            category = o.getString("category"),
                            price = o.getInt("price"),
                            weightKg = o.getDouble("weight"),
                        ),
                    )
                }
            }
        }

        return MiamiRpCatalog(
            gameName = root.optString("gameName", "MIAMI RP"),
            version = root.optString("version", "0.5.0-alpha"),
            startingCash = root.optInt("startingCash", 1500),
            startingBank = root.optInt("startingBank", 5000),
            maxCarryWeightKg = root.optDouble("maxCarryWeightKg", 30.0),
            districts = districts,
            factions = factions,
            jobs = jobs,
            vehicles = vehicles,
            properties = properties,
            shopItems = shopItems,
        )
    }
}
