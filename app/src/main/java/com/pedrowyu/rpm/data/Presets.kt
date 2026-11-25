package com.pedrowyu.rpm.data

import com.pedrowyu.rpm.gateway.RpcActivity

/** Um preset pronto que vira presença ao tocar. */
data class Preset(
    val name: String,
    val type: Int = 0,          // 0 Jogando, 2 Ouvindo, 3 Assistindo, 5 Competindo
    val details: String? = null,
    val state: String? = null,
) {
    fun toActivity() = RpcActivity(
        name = name,
        type = type,
        details = details,
        state = state,
        startTimestamp = System.currentTimeMillis(),
    )
}

data class PresetGroup(val title: String, val presets: List<Preset>)

/** Catálogos usados pelas telas App RPM, Mídia e Música. */
object Presets {
    val appRpm = listOf(
        PresetGroup("Nintendo Switch", listOf(
            Preset("The Legend of Zelda: Tears of the Kingdom"),
            Preset("Super Smash Bros. Ultimate"),
            Preset("Mario Kart 8 Deluxe"),
            Preset("Animal Crossing: New Horizons"),
            Preset("Splatoon 3"),
            Preset("Pokémon Scarlet & Violet"),
        )),
        PresetGroup("Xbox", listOf(
            Preset("Halo Infinite"),
            Preset("Forza Horizon 5"),
            Preset("Sea of Thieves"),
            Preset("Starfield"),
            Preset("Gears 5"),
        )),
        PresetGroup("PlayStation", listOf(
            Preset("God of War Ragnarök"),
            Preset("Spider-Man 2"),
            Preset("The Last of Us Part II"),
            Preset("Gran Turismo 7"),
            Preset("Bloodborne"),
        )),
        PresetGroup("PC", listOf(
            Preset("Counter-Strike 2"),
            Preset("Valorant"),
            Preset("League of Legends"),
            Preset("Minecraft"),
            Preset("Grand Theft Auto V"),
            Preset("Fortnite"),
        )),
        PresetGroup("Mobile", listOf(
            Preset("Genshin Impact"),
            Preset("Honkai: Star Rail"),
            Preset("Free Fire"),
            Preset("Call of Duty: Mobile"),
            Preset("Clash Royale"),
            Preset("Wuthering Waves"),
        )),
    )

    val media = listOf(
        PresetGroup("Vídeo", listOf(
            Preset("YouTube", type = 3, details = "Assistindo um vídeo"),
            Preset("Netflix", type = 3, details = "Assistindo uma série"),
            Preset("Twitch", type = 3, details = "Assistindo uma live"),
            Preset("Prime Video", type = 3),
        )),
        PresetGroup("Anime", listOf(
            Preset("Crunchyroll", type = 3, details = "Assistindo anime"),
            Preset("Anime", type = 3, details = "Assistindo um episódio"),
            Preset("HIDIVE", type = 3, details = "Assistindo anime"),
        )),
    )

    val music = listOf(
        PresetGroup("Música", listOf(
            Preset("Spotify", type = 2, details = "Ouvindo música"),
            Preset("YouTube Music", type = 2, details = "Ouvindo música"),
            Preset("Deezer", type = 2, details = "Ouvindo música"),
            Preset("SoundCloud", type = 2, details = "Ouvindo música"),
            Preset("Apple Music", type = 2, details = "Ouvindo música"),
        )),
    )
}
