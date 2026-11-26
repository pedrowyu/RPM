package com.pedrowyu.rpm.data

import com.pedrowyu.rpm.gateway.RpcActivity
import java.net.URLEncoder

/** Um preset pronto que vira presença ao tocar. */
data class Preset(
    val name: String,
    val type: Int = 0,          // 0 Jogando, 2 Ouvindo, 3 Assistindo, 5 Competindo
    val details: String? = null,
    val state: String? = null,
    /** Pacote do app no celular (ícone e link da Play Store). */
    val packageName: String? = null,
    /** Link fixo de capa, quando já se sabe qual usar. */
    val imageUrl: String? = null,
    /** false para jogos que não estão na Steam e teriam capa errada por nome parecido. */
    val steam: Boolean = true,
    /** Nome usado na busca da capa, quando difere do nome mostrado. */
    val search: String? = null,
    /** Busca específica na Wikipedia, quando o nome sozinho não acha a página certa. */
    val wiki: String? = null,
) {
    val searchName: String get() = search ?: name

    fun toActivity() = RpcActivity(
        name = name,
        type = type,
        details = details,
        state = state,
        startTimestamp = System.currentTimeMillis(),
    )
}

data class PresetGroup(val title: String, val presets: List<Preset>)

/** Catálogo da tela Presets RPM. */
object Presets {
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    /** Botões de loja por plataforma (só aparecem para quem vê seu perfil). */
    fun botoes(p: Preset, plataforma: String, steamId: String?): List<Pair<String, String>> = when (plataforma) {
        "PlayStation" -> listOf("Ver na PlayStation Store" to "https://store.playstation.com/pt-br/search/${enc(p.searchName)}")
        "Xbox" -> listOf("Ver na loja Xbox" to "https://www.xbox.com/pt-BR/search/results/games?q=${enc(p.searchName)}")
        "PC" -> steamId?.let { listOf("Ver na Steam" to "https://store.steampowered.com/app/$it") } ?: emptyList()
        "Mobile" -> p.packageName?.let { listOf("Ver na Play Store" to "https://play.google.com/store/apps/details?id=$it") } ?: emptyList()
        else -> emptyList()
    }

    val appRpm = listOf(
        PresetGroup("PlayStation", listOf(
            Preset("Grand Theft Auto VI", steam = false, wiki = "Grand Theft Auto VI"),
            Preset("God of War Ragnarök"),
            Preset("God of War", wiki = "God of War 2018 video game"),
            Preset("Marvel's Spider-Man 2"),
            Preset("Marvel's Spider-Man Remastered"),
            Preset("Marvel's Spider-Man: Miles Morales"),
            Preset("The Last of Us Part I"),
            Preset("The Last of Us Part II Remastered"),
            Preset("Ghost of Tsushima"),
            Preset("Ghost of Yōtei", steam = false),
            Preset("Horizon Forbidden West"),
            Preset("Horizon Zero Dawn"),
            Preset("Ratchet & Clank: Rift Apart"),
            Preset("Uncharted 4: A Thief's End", steam = false),
            Preset("Gran Turismo 7", steam = false),
            Preset("Bloodborne", steam = false),
            Preset("Demon's Souls", steam = false, wiki = "Demon's Souls 2020 video game"),
            Preset("Astro Bot", steam = false, wiki = "Astro Bot 2024 video game"),
            Preset("Death Stranding 2: On the Beach", steam = false),
            Preset("Stellar Blade"),
            Preset("Days Gone"),
            Preset("Returnal"),
            Preset("EA Sports FC 25"),
        )),
        PresetGroup("Xbox", listOf(
            Preset("Grand Theft Auto VI", steam = false, wiki = "Grand Theft Auto VI"),
            Preset("Halo Infinite"),
            Preset("Halo: The Master Chief Collection"),
            Preset("Forza Horizon 5"),
            Preset("Forza Motorsport"),
            Preset("Sea of Thieves"),
            Preset("Starfield"),
            Preset("Gears 5"),
            Preset("Gears of War: Reloaded"),
            Preset("Indiana Jones and the Great Circle"),
            Preset("Avowed"),
            Preset("Senua's Saga: Hellblade II"),
            Preset("Microsoft Flight Simulator 2024"),
            Preset("Call of Duty: Black Ops 6"),
            Preset("Grounded"),
            Preset("State of Decay 2"),
            Preset("Fallout 4"),
            Preset("The Elder Scrolls V: Skyrim Special Edition"),
            Preset("Ninja Gaiden 2 Black"),
        )),
        PresetGroup("PC", listOf(
            Preset("Counter-Strike 2"),
            Preset("Valorant", steam = false, imageUrl = "https://cdn.discordapp.com/app-icons/700136079562375258/e55fc8259df1548328f977d302779ab7.png?size=1024"),
            Preset("League of Legends", steam = false),
            Preset("Dota 2"),
            Preset("Minecraft", steam = false, wiki = "Minecraft video game"),
            Preset("Fortnite", steam = false),
            Preset("Grand Theft Auto V"),
            Preset("Red Dead Redemption 2"),
            Preset("Elden Ring"),
            Preset("Cyberpunk 2077"),
            Preset("Baldur's Gate 3"),
            Preset("Apex Legends"),
            Preset("Marvel Rivals"),
            Preset("PUBG: Battlegrounds"),
            Preset("Overwatch 2"),
            Preset("Tom Clancy's Rainbow Six Siege"),
            Preset("Rust"),
            Preset("Terraria"),
            Preset("Stardew Valley"),
            Preset("Hollow Knight: Silksong"),
            Preset("The Sims 4"),
            Preset("Euro Truck Simulator 2"),
        )),
        PresetGroup("Mobile", listOf(
            Preset("Genshin Impact", packageName = "com.miHoYo.GenshinImpact", steam = false),
            Preset("Honkai: Star Rail", packageName = "com.HoYoverse.hkrpgoversea", steam = false),
            Preset("Zenless Zone Zero", packageName = "com.HoYoverse.Nap", steam = false),
            Preset("Wuthering Waves", packageName = "com.kurogame.wutheringwaves.global"),
            Preset("Free Fire", packageName = "com.dts.freefireth", steam = false, wiki = "Garena Free Fire"),
            Preset("Free Fire MAX", packageName = "com.dts.freefiremax", steam = false, wiki = "Garena Free Fire"),
            Preset("Call of Duty: Mobile", packageName = "com.activision.callofduty.shooter", steam = false),
            Preset("PUBG Mobile", packageName = "com.tencent.ig", steam = false),
            Preset("Clash Royale", packageName = "com.supercell.clashroyale", steam = false),
            Preset("Clash of Clans", packageName = "com.supercell.clashofclans", steam = false),
            Preset("Brawl Stars", packageName = "com.supercell.brawlstars", steam = false),
            Preset("Mobile Legends: Bang Bang", packageName = "com.mobile.legends", steam = false),
            Preset("Pokémon GO", packageName = "com.nianticlabs.pokemongo", steam = false),
            Preset("Minecraft", packageName = "com.mojang.minecraftpe", steam = false, wiki = "Minecraft video game"),
            Preset("Roblox", packageName = "com.roblox.client", steam = false, wiki = "Roblox"),
            Preset("Subway Surfers", packageName = "com.kiloo.subwaysurf", steam = false),
            Preset("Stumble Guys", packageName = "com.kitkagames.fallbuddies"),
            Preset("Among Us", packageName = "com.innersloth.spacemafia"),
        )),
        PresetGroup("Nintendo Switch", listOf(
            Preset("Mario Kart World", steam = false),
            Preset("Donkey Kong Bananza", steam = false),
            Preset("The Legend of Zelda: Tears of the Kingdom", steam = false),
            Preset("The Legend of Zelda: Breath of the Wild", steam = false),
            Preset("Super Mario Odyssey", steam = false),
            Preset("Super Mario Bros. Wonder", steam = false),
            Preset("Mario Kart 8 Deluxe", steam = false),
            Preset("Super Smash Bros. Ultimate", steam = false),
            Preset("Animal Crossing: New Horizons", steam = false),
            Preset("Splatoon 3", steam = false),
            Preset("Pokémon Scarlet and Violet", steam = false),
            Preset("Pokémon Legends: Z-A", steam = false),
            Preset("Metroid Prime 4: Beyond", steam = false),
            Preset("Kirby and the Forgotten Land", steam = false),
            Preset("Xenoblade Chronicles 3", steam = false),
            Preset("Luigi's Mansion 3", steam = false),
            Preset("Super Mario Party Jamboree", steam = false),
            Preset("Fire Emblem: Three Houses", steam = false),
        )),
    )
}
