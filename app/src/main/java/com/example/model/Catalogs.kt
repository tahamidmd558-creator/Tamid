package com.example.model

object GameCatalog {

    val cars: List<CarSpec> = listOf(
        CarSpec(
            id = "apex_gtr",
            name = "Apex GT-R",
            tier = "S1",
            price = 0,
            baseTopSpeedKmh = 278f,
            baseAccel = 0.78f,
            baseHandling = 0.80f,
            baseNitro = 0.74f,
            defaultPaintHex = "#00E5FF",
            defaultAccentHex = "#FF9F0A",
            style = CarBodyStyle.COUPE
        ),
        CarSpec(
            id = "kuro_shiden",
            name = "Kuro Shiden",
            tier = "S1",
            price = 0,
            baseTopSpeedKmh = 266f,
            baseAccel = 0.80f,
            baseHandling = 0.90f,
            baseNitro = 0.78f,
            defaultPaintHex = "#FF375F",
            defaultAccentHex = "#FFFFFF",
            widthScale = 1.03f,
            wingHeight = 0.50f,
            style = CarBodyStyle.JDM
        ),
        CarSpec(
            id = "solstice_v8",
            name = "Solstice V8",
            tier = "S2",
            price = 18000,
            baseTopSpeedKmh = 294f,
            baseAccel = 0.86f,
            baseHandling = 0.72f,
            baseNitro = 0.82f,
            defaultPaintHex = "#FF9F0A",
            defaultAccentHex = "#101824",
            widthScale = 1.07f,
            lengthScale = 1.04f,
            heightScale = 1.05f,
            wingHeight = 0.25f,
            style = CarBodyStyle.MUSCLE
        ),
        CarSpec(
            id = "titan_baja",
            name = "Titan Baja",
            tier = "S2",
            price = 26000,
            baseTopSpeedKmh = 272f,
            baseAccel = 0.88f,
            baseHandling = 0.94f,
            baseNitro = 0.76f,
            defaultPaintHex = "#30D158",
            defaultAccentHex = "#FFD60A",
            widthScale = 1.12f,
            heightScale = 1.24f,
            wingHeight = 0.30f,
            style = CarBodyStyle.RALLY
        ),
        CarSpec(
            id = "valkyrie_rs",
            name = "Valkyrie RS",
            tier = "S3",
            price = 42000,
            baseTopSpeedKmh = 312f,
            baseAccel = 0.90f,
            baseHandling = 0.88f,
            baseNitro = 0.86f,
            defaultPaintHex = "#E8F0FF",
            defaultAccentHex = "#00E5FF",
            widthScale = 1.04f,
            lengthScale = 1.02f,
            heightScale = 0.90f,
            wingHeight = 0.56f,
            style = CarBodyStyle.HYPER
        ),
        CarSpec(
            id = "aether_ex1",
            name = "Aether E-X1",
            tier = "S3",
            price = 58000,
            baseTopSpeedKmh = 320f,
            baseAccel = 0.99f,
            baseHandling = 0.86f,
            baseNitro = 0.92f,
            defaultPaintHex = "#9E7BFF",
            defaultAccentHex = "#00E5FF",
            heightScale = 0.88f,
            wingHeight = 0.42f,
            style = CarBodyStyle.ELECTRIC
        ),
        CarSpec(
            id = "chronos_lm",
            name = "Chronos LM",
            tier = "X",
            price = 82000,
            baseTopSpeedKmh = 340f,
            baseAccel = 0.95f,
            baseHandling = 0.96f,
            baseNitro = 0.90f,
            defaultPaintHex = "#FFD60A",
            defaultAccentHex = "#0A1020",
            widthScale = 1.09f,
            lengthScale = 1.10f,
            heightScale = 0.82f,
            wingHeight = 0.62f,
            style = CarBodyStyle.PROTOTYPE
        ),
        CarSpec(
            id = "nebula_apex",
            name = "Nebula Apex",
            tier = "X",
            price = 120000,
            baseTopSpeedKmh = 358f,
            baseAccel = 1.0f,
            baseHandling = 0.98f,
            baseNitro = 1.0f,
            defaultPaintHex = "#1A2236",
            defaultAccentHex = "#00E5FF",
            widthScale = 1.08f,
            lengthScale = 1.06f,
            heightScale = 0.84f,
            wingHeight = 0.58f,
            style = CarBodyStyle.HYPER
        )
    )

    val tracks: List<TrackSpec> = listOf(
        TrackSpec(
            id = "red_mesa",
            name = "Red Mesa Canyon",
            region = "Southwest Badlands",
            lengthLabel = "4.2 KM",
            difficulty = "PRO",
            defaultWeather = WeatherType.SUNNY,
            defaultTimeOfDay = TimeOfDay.SUNSET,
            erosionStrength = 1.0f,
            ridgeHeight = 28f,
            roadWidth = 14.5f,
            curvatureScale = 1.0f,
            biome = TrackBiome.RED_CANYON,
            seed = 101
        ),
        TrackSpec(
            id = "valspire_alpine",
            name = "Valspire Alpine Pass",
            region = "Glacial Dolomites",
            lengthLabel = "4.8 KM",
            difficulty = "APEX",
            defaultWeather = WeatherType.SNOW,
            defaultTimeOfDay = TimeOfDay.DUSK,
            erosionStrength = 0.9f,
            ridgeHeight = 36f,
            roadWidth = 13.8f,
            curvatureScale = 1.18f,
            biome = TrackBiome.ALPINE_SNOW,
            seed = 202
        ),
        TrackSpec(
            id = "neo_harbor",
            name = "Neo Harbor Viaduct",
            region = "Pacific Bayfront",
            lengthLabel = "3.9 KM",
            difficulty = "PRO",
            defaultWeather = WeatherType.RAIN,
            defaultTimeOfDay = TimeOfDay.NIGHT,
            erosionStrength = 0.55f,
            ridgeHeight = 20f,
            roadWidth = 15.2f,
            curvatureScale = 0.92f,
            biome = TrackBiome.NEON_HARBOR,
            seed = 303
        ),
        TrackSpec(
            id = "solstice_coast",
            name = "Solstice Coastal Cliffs",
            region = "Mediterranean Ridge",
            lengthLabel = "4.4 KM",
            difficulty = "ROOKIE",
            defaultWeather = WeatherType.SUNNY,
            defaultTimeOfDay = TimeOfDay.DAWN,
            erosionStrength = 0.85f,
            ridgeHeight = 24f,
            roadWidth = 15.6f,
            curvatureScale = 0.85f,
            biome = TrackBiome.COASTAL_CLIFF,
            seed = 404
        ),
        TrackSpec(
            id = "obsidian_caldera",
            name = "Obsidian Caldera",
            region = "Volcanic Highlands",
            lengthLabel = "5.1 KM",
            difficulty = "APEX",
            defaultWeather = WeatherType.FOG,
            defaultTimeOfDay = TimeOfDay.SUNSET,
            erosionStrength = 1.2f,
            ridgeHeight = 34f,
            roadWidth = 14.0f,
            curvatureScale = 1.12f,
            biome = TrackBiome.VOLCANIC_RIDGE,
            seed = 505
        ),
        TrackSpec(
            id = "sakura_mist",
            name = "Sakura Mist Valley",
            region = "Kyoto Peaks",
            lengthLabel = "4.0 KM",
            difficulty = "PRO",
            defaultWeather = WeatherType.FOG,
            defaultTimeOfDay = TimeOfDay.NOON,
            erosionStrength = 0.78f,
            ridgeHeight = 26f,
            roadWidth = 14.8f,
            curvatureScale = 1.05f,
            biome = TrackBiome.EMERALD_VALLEY,
            seed = 606
        )
    )

    val paintSwatches: List<Pair<String, String>> = listOf(
        "Cyan Pulse" to "#00E5FF",
        "Solar Flare" to "#FF9F0A",
        "Crimson GT" to "#FF375F",
        "Frost Pearl" to "#E8F0FF",
        "Stealth Carbon" to "#1F2937",
        "Acid Venom" to "#30D158",
        "Ultraviolet" to "#9E7BFF",
        "Apex Gold" to "#FFD60A"
    )

    val accentSwatches: List<Pair<String, String>> = listOf(
        "Amber" to "#FF9F0A",
        "Cyan" to "#00E5FF",
        "White" to "#FFFFFF",
        "Crimson" to "#FF375F",
        "Lime" to "#30D158",
        "Violet" to "#9E7BFF"
    )

    val careerEvents: List<CareerEvent> = listOf(
        // Season 1
        CareerEvent("canyon_1", 0, "I · CANYON DEBUT", "Mesa Dawn Sprint", "solstice_coast", GameMode.QUICK_RACE, WeatherType.SUNNY, TimeOfDay.DAWN, 2, AiDifficulty.ROOKIE, 0, 3500, 320),
        CareerEvent("canyon_2", 0, "I · CANYON DEBUT", "Red Rock Drift", "red_mesa", GameMode.DRIFT_RUSH, WeatherType.SUNNY, TimeOfDay.SUNSET, 1, AiDifficulty.ROOKIE, 1, 4200, 380),
        CareerEvent("canyon_3", 0, "I · CANYON DEBUT", "Dusk Canyon Duel", "red_mesa", GameMode.AI_DUEL, WeatherType.FOG, TimeOfDay.DUSK, 2, AiDifficulty.PRO, 3, 6000, 500),
        // Season 2
        CareerEvent("alpine_1", 1, "II · ALPINE FROST", "Glacier Switchback", "valspire_alpine", GameMode.QUICK_RACE, WeatherType.SNOW, TimeOfDay.NOON, 2, AiDifficulty.PRO, 4, 6500, 540),
        CareerEvent("alpine_2", 1, "II · ALPINE FROST", "Whiteout Time Trial", "valspire_alpine", GameMode.TIME_TRIAL, WeatherType.SNOW, TimeOfDay.DUSK, 2, AiDifficulty.PRO, 6, 7500, 620),
        CareerEvent("alpine_3", 1, "II · ALPINE FROST", "Frost Elimination", "sakura_mist", GameMode.ELIMINATION, WeatherType.FOG, TimeOfDay.DAWN, 2, AiDifficulty.PRO, 8, 9000, 740),
        // Season 3
        CareerEvent("neon_1", 2, "III · NEON STORM", "Rain Viaduct GP", "neo_harbor", GameMode.QUICK_RACE, WeatherType.RAIN, TimeOfDay.NIGHT, 3, AiDifficulty.PRO, 10, 11000, 860),
        CareerEvent("neon_2", 2, "III · NEON STORM", "Midnight Drift King", "neo_harbor", GameMode.DRIFT_RUSH, WeatherType.RAIN, TimeOfDay.NIGHT, 1, AiDifficulty.APEX, 12, 12500, 950),
        CareerEvent("neon_3", 2, "III · NEON STORM", "Stormbreaker Duel", "obsidian_caldera", GameMode.AI_DUEL, WeatherType.RAIN, TimeOfDay.NIGHT, 2, AiDifficulty.APEX, 14, 15000, 1100),
        // Season 4
        CareerEvent("apex_1", 3, "IV · APEX TOUR", "Caldera Inferno", "obsidian_caldera", GameMode.QUICK_RACE, WeatherType.FOG, TimeOfDay.SUNSET, 3, AiDifficulty.APEX, 16, 18000, 1300),
        CareerEvent("apex_2", 3, "IV · APEX TOUR", "Horizon Elimination", "solstice_coast", GameMode.ELIMINATION, WeatherType.SUNNY, TimeOfDay.SUNSET, 3, AiDifficulty.APEX, 19, 22000, 1600),
        CareerEvent("apex_3", 3, "IV · APEX TOUR", "World Final Grand Prix", "red_mesa", GameMode.QUICK_RACE, WeatherType.RAIN, TimeOfDay.DUSK, 3, AiDifficulty.APEX, 22, 35000, 2400)
    )

    val tournaments: List<TournamentDef> = listOf(
        TournamentDef(
            id = "tour_s1_canyon",
            title = "Red Mesa Horizon Cup",
            subtitle = "Sunset eroded canyon · 2 Laps · Pro Grid",
            trackId = "red_mesa",
            weather = WeatherType.SUNNY,
            timeOfDay = TimeOfDay.SUNSET,
            laps = 2,
            endsInHours = 42,
            prizeCredits = 25000,
            seasonPointsPrize = 450
        ),
        TournamentDef(
            id = "tour_s1_neon",
            title = "Neon Storm Masters",
            subtitle = "Heavy night rain · 3 Laps · Wet Grip",
            trackId = "neo_harbor",
            weather = WeatherType.RAIN,
            timeOfDay = TimeOfDay.NIGHT,
            laps = 3,
            endsInHours = 18,
            prizeCredits = 38000,
            seasonPointsPrize = 650
        ),
        TournamentDef(
            id = "tour_s1_alpine",
            title = "Glacier Apex Shootout",
            subtitle = "Snow & volumetric fog · 2 Laps",
            trackId = "valspire_alpine",
            weather = WeatherType.SNOW,
            timeOfDay = TimeOfDay.DUSK,
            laps = 2,
            endsInHours = 96,
            prizeCredits = 32000,
            seasonPointsPrize = 550
        )
    )

    val limitedEvent: TournamentDef = TournamentDef(
        id = "event_obsidian_storm",
        title = "Obsidian Cyclone",
        subtitle = "LIMITED · Foggy Volcanic Twilight · Double Credits",
        trackId = "obsidian_caldera",
        weather = WeatherType.FOG,
        timeOfDay = TimeOfDay.SUNSET,
        laps = 2,
        endsInHours = 11,
        prizeCredits = 45000,
        seasonPointsPrize = 800
    )

    val seasonalRewards: List<SeasonalRewardTier> = listOf(
        SeasonalRewardTier("s1_bronze", "Bronze Circuit", 250, 8000, "BRONZE"),
        SeasonalRewardTier("s1_silver", "Silver Aero", 750, 18000, "SILVER"),
        SeasonalRewardTier("s1_gold", "Gold Apex", 1600, 35000, "GOLD"),
        SeasonalRewardTier("s1_apex", "Apex Legend", 3000, 75000, "LEGEND")
    )

    fun carById(id: String): CarSpec = cars.firstOrNull { it.id == id } ?: cars.first()
    fun trackById(id: String): TrackSpec = tracks.firstOrNull { it.id == id } ?: tracks.first()
}
