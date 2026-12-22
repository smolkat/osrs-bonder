package com.smolkat.osrsbonder.core

object BondCatalog {
    const val DEFAULT_BOND_PRICE = 10_450_000L

    /** Complete verified 150-item OSRS Wiki GE tax-exempt item ID list (plus Coins 995 & Bond 13190). */
    val TAX_EXEMPT_IDS: Set<Int> = setOf(
        233, 314, 315, 317, 329, 331, 333, 335, 347, 351, 355, 359, 361, 365, 377, 379,
        554, 555, 556, 557, 558, 559, 806, 807, 808, 882, 884, 886, 888, 952, 995, 1436,
        1511, 1515, 1517, 1519, 1521, 1704, 1712, 1733, 1735, 1755, 1777, 1779, 1785,
        1891, 1897, 1927, 1933, 1944, 1993, 2140, 2142, 2309, 2315, 2327, 2347, 2552,
        2572, 3008, 3010, 3012, 3014, 3853, 5325, 5329, 5331, 5341, 5343, 6731, 6733,
        6735, 6737, 7936, 8007, 8008, 8009, 8010, 8011, 8013, 8794, 8921, 11105, 11113,
        11118, 11235, 11802, 11804, 11806, 11808, 11824, 11836, 11838, 11920, 11968,
        11972, 11978, 11980, 11998, 12002, 12004, 12821, 12825, 13190, 13263, 13576,
        19493, 19496, 19529, 19544, 19547, 19550, 19553, 20997, 21000, 21003, 21006,
        21015, 21018, 21021, 21024, 21034, 21043, 21047, 21079, 21146, 21166, 22477,
        22966, 22978, 23528, 24417, 24422, 24511, 24514, 24517, 25975, 25985, 26219,
        26233, 26235, 26374, 26382, 26384, 26386, 27235, 27238, 27241, 28790, 29577
    )

    val HERB_RUNS: List<RoutineDef> = listOf(
        herbDef("herb_ranarr", "Ranarr Weed", 32, 5295, 22311, 207, 4752, 8.8),
        herbDef("herb_toadflax", "Toadflax", 38, 5296, 656, 3049, 1798, 8.8),
        herbDef("herb_irit", "Irit Leaf", 44, 5297, 40, 209, 1015, 8.8),
        herbDef("herb_avantoe", "Avantoe", 50, 5298, 206, 211, 1692, 8.8),
        herbDef("herb_kwuarm", "Kwuarm", 56, 5299, 738, 213, 1908, 8.8),
        herbDef("herb_snapdragon", "Snapdragon", 62, 5300, 35046, 3051, 6025, 8.8),
        herbDef("herb_cadantine", "Cadantine", 67, 5301, 1387, 215, 1743, 8.8),
        herbDef("herb_lantadyme", "Lantadyme", 73, 5302, 178, 2485, 1087, 8.8),
        herbDef("herb_dwarf_weed", "Dwarf Weed", 79, 5303, 565, 217, 1120, 8.8),
        herbDef("herb_torstol", "Torstol", 85, 5304, 12601, 219, 3170, 8.8)
    )

    private fun herbDef(
        id: String,
        herbName: String,
        farmingReq: Int,
        seedId: Int,
        seedFallback: Long,
        grimyId: Int,
        grimyFallback: Long,
        yieldPerPatch: Double
    ): RoutineDef = RoutineDef(
        id = id,
        title = "Herb Run: $herbName",
        shortTitle = herbName,
        kind = RoutineKind.HOURLY,
        activeMinutes = 6.0,
        cooldownHours = 1.5,
        membersOnly = true,
        category = "Farming",
        reqSkills = mapOf(Skill.FARMING to farmingReq),
        note = "Uses ultracompost & magic secateurs. Scales with your patch count.",
        tip = "Batch right before logging off — patches grow while you live life.",
        inputs = listOf(
            RoutineItemFlow(seedId, "$herbName seed", 1.0, seedFallback),
            RoutineItemFlow(21483, "Ultracompost", 1.0, 389)
        ),
        outputs = listOf(
            RoutineItemFlow(grimyId, "Grimy $herbName", yieldPerPatch, grimyFallback)
        ),
        herbTier = true,
        scalesWithHerbPatches = true,
        basePatchYield = yieldPerPatch
    )

    val BIRDHOUSE_RUNS: List<RoutineDef> = listOf(
        birdDef("bh_redwood", "Redwood", 89, 19669, 744, 13.64),
        birdDef("bh_magic", "Magic", 74, 1513, 673, 12.6),
        birdDef("bh_yew", "Yew", 59, 1515, 84, 11.4, logsExempt = true),
        birdDef("bh_maple", "Maple", 44, 1517, 8, 10.0, logsExempt = true),
        birdDef("bh_willow", "Willow", 24, 1519, 25, 8.2, logsExempt = true),
        birdDef("bh_oak", "Oak", 14, 1521, 37, 6.2, logsExempt = true)
    )

    private fun birdDef(
        id: String,
        wood: String,
        hunterReq: Int,
        logId: Int,
        logFallback: Long,
        expectedNests: Double,
        logsExempt: Boolean = false
    ): RoutineDef = RoutineDef(
        id = id,
        title = "Bird House Run ($wood)",
        shortTitle = "$wood Birdhouses",
        kind = RoutineKind.HOURLY,
        activeMinutes = 1.5,
        cooldownHours = 0.85,
        membersOnly = true,
        category = "Hunter",
        reqSkills = mapOf(Skill.HUNTER to hunterReq, Skill.CRAFTING to 5),
        note = "4 bird houses on Fossil Island. Uses Wiki nest drop proportions (empty, seed, ring, red egg).",
        tip = "Do just 1–2 runs/day at coffee & dinner — skip overnight runs!",
        inputs = listOf(
            RoutineItemFlow(logId, "$wood logs", 4.0, logFallback, logsExempt),
            RoutineItemFlow(0, "Digsite pendant charge", 0.2, 1155),
            RoutineItemFlow(5318, "Potato seed", 40.0, 6)
        ),
        outputs = listOf(
            RoutineItemFlow(5075, "Bird nest (empty)", expectedNests * 0.4862, 3378),
            RoutineItemFlow(0, "Bird nest (seed)", expectedNests * 0.2302, 5384),
            RoutineItemFlow(0, "Bird nest (ring)", expectedNests * 0.2593, 3814),
            RoutineItemFlow(0, "Bird nest (red egg)", expectedNests * 0.0243, 9298)
        ),
        birdHouseTier = true
    )

    val STANDALONE_ROUTINES: List<RoutineDef> = listOf(
        RoutineDef(
            id = "zaff_battlestaves",
            title = "Zaff's Daily Battlestaves",
            shortTitle = "Battlestaves",
            kind = RoutineKind.DAILY,
            activeMinutes = 0.5,
            cooldownHours = 24.0,
            membersOnly = true,
            category = "Daily",
            reqDiary = DiaryTier.EASY,
            note = "Claim discounted battlestaves in Varrock. Scales with Varrock Diary (15/30/60/120).",
            tip = "Takes 30 seconds at the GE every day — effortless bond upkeep.",
            inputs = listOf(RoutineItemFlow(995, "Coins", 7000.0, 1, taxExempt = true)),
            outputs = listOf(RoutineItemFlow(1391, "Battlestaff", 1.0, 7709)),
            scalesWithVarrockDiary = true
        ),
        RoutineDef(
            id = "nmz_herb_boxes",
            title = "NMZ Daily Herb Boxes",
            shortTitle = "NMZ Herbs",
            kind = RoutineKind.DAILY,
            activeMinutes = 1.5,
            cooldownHours = 24.0,
            membersOnly = true,
            category = "Daily",
            note = "Redeem 15 herb boxes/day (142,500 NMZ points) from Dominic Onion.",
            tip = "Bank them during the week and sell once right before bond renewal.",
            inputs = emptyList(),
            outputs = listOf(
                RoutineItemFlow(207, "Grimy ranarr weed", 9.0, 4726),
                RoutineItemFlow(211, "Grimy avantoe", 4.9, 1672),
                RoutineItemFlow(209, "Grimy irit leaf", 6.6, 1225),
                RoutineItemFlow(213, "Grimy kwuarm", 4.1, 1774),
                RoutineItemFlow(215, "Grimy cadantine", 3.3, 1707),
                RoutineItemFlow(217, "Grimy dwarf weed", 2.5, 1182),
                RoutineItemFlow(2485, "Grimy lantadyme", 2.5, 1015),
                RoutineItemFlow(203, "Grimy tarromin", 14.8, 333)
            )
        ),
        RoutineDef(
            id = "miscellania",
            title = "Kingdom of Miscellania",
            shortTitle = "Miscellania",
            kind = RoutineKind.DAILY,
            activeMinutes = 0.75,
            cooldownHours = 24.0,
            membersOnly = true,
            category = "Daily",
            reqSkills = mapOf(Skill.WOODCUTTING to 45, Skill.HERBLORE to 35, Skill.FARMING to 10),
            note = "Check approval (75k/day upkeep) — requires Throne of Miscellania / Royal Trouble.",
            tip = "Keep 1.5M+ in coffers so you only visit once every 2–3 days!",
            inputs = listOf(RoutineItemFlow(995, "Coins", 75_000.0, 1, taxExempt = true)),
            outputs = listOf(
                RoutineItemFlow(453, "Coal", 546.0, 141),
                RoutineItemFlow(207, "Grimy ranarr weed", 1.96, 4726),
                RoutineItemFlow(211, "Grimy avantoe", 3.91, 1672),
                RoutineItemFlow(209, "Grimy irit leaf", 3.91, 1225),
                RoutineItemFlow(213, "Grimy kwuarm", 1.96, 1774),
                RoutineItemFlow(215, "Grimy cadantine", 1.96, 1707),
                RoutineItemFlow(217, "Grimy dwarf weed", 1.96, 1182),
                RoutineItemFlow(2485, "Grimy lantadyme", 1.96, 1015),
                RoutineItemFlow(1619, "Uncut ruby", 0.41, 906),
                RoutineItemFlow(1621, "Uncut emerald", 0.83, 406),
                RoutineItemFlow(1617, "Uncut diamond", 0.10, 2165)
            )
        ),
        RoutineDef(
            id = "jute_fibre_run",
            title = "Jute Fibre Hops Run",
            shortTitle = "Jute Hops",
            kind = RoutineKind.HOURLY,
            activeMinutes = 5.0,
            cooldownHours = 1.0,
            membersOnly = true,
            category = "Farming",
            reqSkills = mapOf(Skill.FARMING to 13),
            note = "5 hops patches (protect or ultracompost). Low seed cost & huge profit.",
            tip = "Great low-risk run for early-game accounts without high Farming!",
            inputs = listOf(
                RoutineItemFlow(5306, "Jute seed", 15.0, 5),
                RoutineItemFlow(21483, "Ultracompost", 5.0, 389)
            ),
            outputs = listOf(RoutineItemFlow(5931, "Jute fibre", 135.0, 1116))
        ),
        RoutineDef(
            id = "yanillian_hops",
            title = "Yanillian Hops Run",
            shortTitle = "Yanillian",
            kind = RoutineKind.HOURLY,
            activeMinutes = 5.5,
            cooldownHours = 1.0,
            membersOnly = true,
            category = "Farming",
            reqSkills = mapOf(Skill.FARMING to 16),
            note = "Protected with Tomatoes(5). Zero dead patches, steady demand.",
            tip = "Combine with herb runs if you still have daily play minutes left.",
            inputs = listOf(
                RoutineItemFlow(5309, "Yanillian seed", 20.0, 5),
                RoutineItemFlow(5968, "Tomatoes(5)", 5.0, 529),
                RoutineItemFlow(21483, "Ultracompost", 5.0, 389)
            ),
            outputs = listOf(RoutineItemFlow(5998, "Yanillian hops", 135.0, 702))
        ),
        RoutineDef(
            id = "cactus_spines",
            title = "Pick Cactus Spines",
            shortTitle = "Cactus Spines",
            kind = RoutineKind.HOURLY,
            activeMinutes = 1.0,
            cooldownHours = 1.0,
            membersOnly = true,
            category = "Farming",
            reqSkills = mapOf(Skill.FARMING to 55),
            note = "Al Kharid & Farming Guild patches. Zero seed cost once planted.",
            tip = "Free 1-minute stop whenever you're passing Al Kharid.",
            inputs = emptyList(),
            outputs = listOf(RoutineItemFlow(6016, "Cactus spine", 20.0, 1568))
        ),
        RoutineDef(
            id = "thirus_dynamite",
            title = "Dynamite from Thirus",
            shortTitle = "Dynamite",
            kind = RoutineKind.DAILY,
            activeMinutes = 0.5,
            cooldownHours = 24.0,
            membersOnly = true,
            category = "Daily",
            note = "Claim free daily Dynamite in Lovakengj (Kourend Diary tiers).",
            tip = "Quick bonus while doing Kourend herb patch.",
            inputs = emptyList(),
            outputs = listOf(RoutineItemFlow(13573, "Dynamite", 80.0, 105))
        ),
        RoutineDef(
            id = "brew_chefs_delight",
            title = "Brew Chef's Delight(m)",
            shortTitle = "Brewing",
            kind = RoutineKind.MULTI_DAY,
            activeMinutes = 4.0,
            cooldownHours = 48.0,
            membersOnly = true,
            category = "Passive",
            reqSkills = mapOf(Skill.COOKING to 54),
            note = "Every 48h collect matured ale from Keldagrim & Port Phasmatys vats.",
            tip = "Only takes ~4 minutes every 2 days once set up!",
            inputs = listOf(
                RoutineItemFlow(6008, "Barley malt", 6.0, 1252),
                RoutineItemFlow(1919, "Beer glass", 24.0, 28),
                RoutineItemFlow(1975, "Chocolate dust", 12.0, 53),
                RoutineItemFlow(1929, "Bucket of water", 6.0, 31)
            ),
            outputs = listOf(
                RoutineItemFlow(5757, "Chef's delight(m)", 15.0, 32_449),
                RoutineItemFlow(5755, "Chef's delight", 5.5, 215)
            )
        ),
        // F2P Low-Effort Launchpad (for earning the very first bond without burnout)
        RoutineDef(
            id = "f2p_high_alch",
            title = "F2P High Alch (Rune Platebody)",
            shortTitle = "F2P Alch",
            kind = RoutineKind.F2P_SESSION,
            activeMinutes = 15.0,
            cooldownHours = 0.0,
            membersOnly = false,
            category = "F2P",
            reqSkills = mapOf(Skill.MAGIC to 55),
            note = "250 casts in 15 min (exact HA value: 38,400 gp). 0% GE tax on alch!",
            tip = "If live price shows negative, switch to a cheaper rune item (e.g. Rune platelegs/longsword).",
            inputs = listOf(
                RoutineItemFlow(1127, "Rune platebody", 250.0, 38_400),
                RoutineItemFlow(561, "Nature rune", 250.0, 136)
            ),
            outputs = listOf(
                RoutineItemFlow(995, "Coins", 250.0 * 38_400.0, 1, taxExempt = true)
            )
        ),
        RoutineDef(
            id = "f2p_sapphire_necklaces",
            title = "F2P Craft Sapphire Necklaces",
            shortTitle = "Sapphire Neck.",
            kind = RoutineKind.F2P_SESSION,
            activeMinutes = 15.0,
            cooldownHours = 0.0,
            membersOnly = false,
            category = "F2P",
            reqSkills = mapOf(Skill.CRAFTING to 22),
            note = "Low-click Edgeville furnace run (~400/15m). Solid early F2P XP + GP.",
            tip = "Keep sessions to 15 min so crafting stays relaxing.",
            inputs = listOf(
                RoutineItemFlow(2357, "Gold bar", 400.0, 120),
                RoutineItemFlow(1607, "Sapphire", 400.0, 420)
            ),
            outputs = listOf(
                RoutineItemFlow(1656, "Sapphire necklace", 400.0, 950)
            )
        ),
        RoutineDef(
            id = "f2p_emerald_necklaces",
            title = "F2P Craft Emerald Necklaces",
            shortTitle = "Emerald Neck.",
            kind = RoutineKind.F2P_SESSION,
            activeMinutes = 15.0,
            cooldownHours = 0.0,
            membersOnly = false,
            category = "F2P",
            reqSkills = mapOf(Skill.CRAFTING to 29),
            note = "AFK Edgeville furnace (~400/15m) — steady F2P money maker.",
            tip = "Check live prices above before buying bulk bars.",
            inputs = listOf(
                RoutineItemFlow(2357, "Gold bar", 400.0, 120),
                RoutineItemFlow(1605, "Emerald", 400.0, 620)
            ),
            outputs = listOf(
                RoutineItemFlow(1658, "Emerald necklace", 400.0, 1_150)
            )
        ),
        RoutineDef(
            id = "f2p_raw_anchors_pizza",
            title = "F2P Make Anchovy Pizzas",
            shortTitle = "Anchovy Pizza",
            kind = RoutineKind.F2P_SESSION,
            activeMinutes = 15.0,
            cooldownHours = 0.0,
            membersOnly = false,
            category = "F2P",
            reqSkills = mapOf(Skill.COOKING to 55),
            note = "Zero burn risk! Combine plain pizza + cooked anchovies (~550/15m).",
            tip = "Very chill bankstanding task for a 15-min break.",
            inputs = listOf(
                RoutineItemFlow(2289, "Plain pizza", 550.0, 480),
                RoutineItemFlow(319, "Anchovies", 550.0, 140)
            ),
            outputs = listOf(
                RoutineItemFlow(2297, "Anchovy pizza", 550.0, 920)
            )
        ),
        RoutineDef(
            id = "f2p_iron_bars",
            title = "F2P Smelt Steel Bars",
            shortTitle = "Steel Bars",
            kind = RoutineKind.F2P_SESSION,
            activeMinutes = 15.0,
            cooldownHours = 0.0,
            membersOnly = false,
            category = "F2P",
            reqSkills = mapOf(Skill.SMITHING to 30),
            note = "Low-effort smelting at Edgeville (~260/15m).",
            tip = "Pair with a podcast; always sell after checking 1h average.",
            inputs = listOf(
                RoutineItemFlow(440, "Iron ore", 260.0, 120),
                RoutineItemFlow(453, "Coal", 520.0, 141)
            ),
            outputs = listOf(
                RoutineItemFlow(2353, "Steel bar", 260.0, 490)
            )
        )
    )

    /** Curated high-liquidity, low-attention GE flipping staples suitable for bond upkeep. */
    val FLIP_CANDIDATES: List<FlipCandidateDef> = listOf(
        // Runes (ultra high liquidity, minimal babysitting)
        FlipCandidateDef(561, "Nature rune", "Runes", 18000, false, 108, 113, 12_000_000),
        FlipCandidateDef(560, "Death rune", "Runes", 18000, false, 185, 194, 15_000_000),
        FlipCandidateDef(565, "Blood rune", "Runes", 18000, true, 235, 246, 18_000_000),
        FlipCandidateDef(566, "Soul rune", "Runes", 18000, true, 252, 266, 9_000_000),
        FlipCandidateDef(21880, "Wrath rune", "Runes", 18000, true, 285, 302, 5_000_000),
        FlipCandidateDef(563, "Law rune", "Runes", 18000, false, 128, 135, 8_000_000),
        FlipCandidateDef(562, "Chaos rune", "Runes", 18000, false, 68, 72, 11_000_000),
        FlipCandidateDef(564, "Cosmic rune", "Runes", 18000, false, 155, 164, 3_500_000),
        FlipCandidateDef(9075, "Astral rune", "Runes", 10000, true, 120, 128, 4_000_000),
        // Herbs & Supplies
        FlipCandidateDef(207, "Grimy ranarr weed", "Herbs", 11000, true, 4700, 4920, 350_000),
        FlipCandidateDef(3051, "Grimy snapdragon", "Herbs", 11000, true, 5880, 6150, 260_000),
        FlipCandidateDef(3049, "Grimy toadflax", "Herbs", 11000, true, 1750, 1840, 400_000),
        FlipCandidateDef(211, "Grimy avantoe", "Herbs", 13000, true, 1650, 1740, 300_000),
        FlipCandidateDef(213, "Grimy kwuarm", "Herbs", 13000, true, 1760, 1860, 280_000),
        FlipCandidateDef(21483, "Ultracompost", "Supplies", 13000, true, 380, 402, 900_000),
        FlipCandidateDef(2, "Steel cannonball", "Ammo", 11000, true, 215, 226, 22_000_000),
        FlipCandidateDef(12934, "Zulrah's scales", "Supplies", 30000, true, 152, 160, 30_000_000),
        FlipCandidateDef(21820, "Revenant ether", "Supplies", 30000, true, 165, 175, 10_000_000),
        FlipCandidateDef(11230, "Dragon dart", "Ammo", 11000, true, 2200, 2310, 1_500_000),
        FlipCandidateDef(21326, "Amethyst arrow", "Ammo", 11000, true, 195, 206, 2_500_000),
        // Potions & Food
        FlipCandidateDef(2434, "Prayer potion(4)", "Potions", 2000, true, 7600, 7950, 800_000),
        FlipCandidateDef(3024, "Super restore(4)", "Potions", 2000, true, 8900, 9320, 650_000),
        FlipCandidateDef(6685, "Saradomin brew(4)", "Potions", 2000, true, 6400, 6720, 700_000),
        FlipCandidateDef(12695, "Super combat potion(4)", "Potions", 2000, true, 9600, 10_050, 450_000),
        FlipCandidateDef(12625, "Stamina potion(4)", "Potions", 2000, true, 7900, 8300, 500_000),
        FlipCandidateDef(385, "Shark", "Food", 10000, true, 620, 655, 2_800_000),
        FlipCandidateDef(13441, "Anglerfish", "Food", 10000, true, 1280, 1345, 1_500_000),
        FlipCandidateDef(3144, "Cooked karambwan", "Food", 10000, true, 540, 570, 2_400_000),
        // Resources & F2P-friendly flips
        FlipCandidateDef(536, "Dragon bones", "Bones", 7500, true, 2450, 2580, 2_200_000),
        FlipCandidateDef(2353, "Steel bar", "Bars", 10000, false, 480, 505, 1_800_000),
        FlipCandidateDef(2361, "Adamantite bar", "Bars", 10000, false, 1890, 1980, 1_400_000),
        FlipCandidateDef(2363, "Runite bar", "Bars", 10000, false, 12_100, 12_650, 1_000_000),
        FlipCandidateDef(1391, "Battlestaff", "Crafting", 11000, true, 7350, 7650, 750_000),
        FlipCandidateDef(1747, "Black dragonhide", "Crafting", 11000, true, 3050, 3200, 800_000),
        FlipCandidateDef(2503, "Black d'hide body", "Gear", 70, true, 7900, 8320, 420_000),
        FlipCandidateDef(1127, "Rune platebody", "F2P Gear", 70, false, 38_100, 39_100, 180_000),
        FlipCandidateDef(1515, "Yew logs", "Logs", 12000, false, 232, 245, 3_600_000),
        FlipCandidateDef(1513, "Magic logs", "Logs", 12000, true, 1050, 1110, 2_400_000),
        FlipCandidateDef(453, "Coal", "Ores", 13000, false, 138, 146, 5_500_000),
        FlipCandidateDef(1617, "Uncut diamond", "Gems", 10000, false, 2120, 2230, 600_000)
    )

    val WELLNESS_TIPS: List<String> = listOf(
        "20-20-20 rule: look 20 ft away for 20 seconds.",
        "Sip some water before your next GE check.",
        "Unclench your jaw and drop your shoulders.",
        "Stand up & stretch your wrists for 30 seconds.",
        "Bond upkeep works for YOU — never skip sleep for pixels.",
        "Hit your target? Log off with zero guilt and enjoy your day.",
        "A 6-minute herb run beats a 3-hour grind every time.",
        "Slow, steady passive flips free up hours of real life."
    )
}
