package com.pokedaisy.app.plugins

import com.pokedaisy.app.companion.data.save.BoxSlot
import com.pokedaisy.app.companion.data.save.Gen3BoxMon
import com.pokedaisy.app.companion.data.save.Gen3Names
import com.pokedaisy.app.companion.data.save.Gen3Rules
import com.pokedaisy.app.companion.data.save.Gen3SaveEditor
import com.pokedaisy.app.companion.data.save.MonRef
import com.pokedaisy.app.companion.data.save.MonSaveEditor
import com.pokedaisy.app.companion.data.save.SaveEditRefused
import com.pokedaisy.app.companion.data.save.putU16
import com.pokedaisy.app.companion.data.save.putU32
import com.pokedaisy.app.companion.i18n.tr
import kotlin.random.Random

/**
 * ADD POKéMON for every Gen 3 save the editor opens: retail, the CFRU hacks (plain records, the ball in the growth
 * substruct, a hidden-ability bit) and the expansion hacks (packed records), SoulGold included. The record is built the
 * way CreateBoxMon fills one - personality, OT, nickname = the species' name, experience for the level, the level-up moves
 * it would know (GiveBoxMonInitialMoveset), PP, base friendship 70, met data - and goes in through the editor's
 * [Gen3SaveEditor.putIncoming], which checks it reads back, then the Pokédex is marked as a catch marks it.
 */
object Gen3MonCreator : MonCreator {
    private const val BALL_POKE = 4
    /** METLOC_FATEFUL_ENCOUNTER: the summary's "met in a fateful encounter". */
    private const val MET_FATEFUL = 0xFF
    private const val LANGUAGE_ENGLISH = 2
    private const val FLAG_HAS_SPECIES = 0x02
    private const val FRIENDSHIP = 70
    private const val SPECIES_SMEARGLE = 235
    private const val MOVE_SKETCH = 166

    override fun handles(editor: MonSaveEditor): Boolean = editor is Gen3SaveEditor

    override fun species(editor: MonSaveEditor): List<Int> {
        val e = editor as Gen3SaveEditor
        val rules = e.data.rules
        return e.allSpecies(regionalOnly = false).filter { !rules.speciesName(it).isNullOrBlank() }
            .sortedBy { rules.nationalDex(it) ?: Int.MAX_VALUE }
    }

    override fun speciesLabel(editor: MonSaveEditor, species: Int): String {
        val rules = (editor as Gen3SaveEditor).data.rules
        val name = rules.speciesName(species)?.uppercase() ?: "#$species"
        return rules.nationalDex(species)?.let { "No.${it.toString().padStart(3, '0')} $name" } ?: name
    }

    override fun create(editor: MonSaveEditor, at: BoxSlot, species: Int, level: Int) {
        val e = editor as Gen3SaveEditor
        val data = e.data
        val rules = data.rules
        require(level in 1..100) { "level $level" }
        require(species in species(e)) { "species $species" }
        if (e.monAt(MonRef.Pc(at)) != null) throw SaveEditRefused(tr("That slot isn't empty"))

        val record = build(
            rules = rules, species = species, level = level,
            otId = (data.trainerId.toLong() and 0xFFFF) or ((data.secretId.toLong() and 0xFFFF) shl 16),
            otName = data.trainerNameBytes.copyOf(7), otFemale = data.isFemale,
            metGame = metGame(e), language = language(e), random = Random.Default,
        )
        e.putIncoming(MonRef.Pc(at), record)
        e.markCaught(species, Gen3BoxMon.read(record, 0, rules).personality)
    }

    /** The 80-byte record (see the class doc). Public for tests. */
    fun build(
        rules: Gen3Rules, species: Int, level: Int, otId: Long, otName: ByteArray, otFemale: Boolean,
        metGame: Int, language: Int, random: Random,
    ): ByteArray {
        val packed = rules.packedRecords
        val cfru = rules.hiddenAbilityBit
        val personality = random.nextLong(0, 0x1_0000_0000L)

        val header = ByteArray(0x20)
        putU32(header, 0x00, personality)
        putU32(header, 0x04, otId and 0xFFFFFFFFL)
        val name = nicknameOf(rules, species)
        Gen3Names.encode(name.take(Gen3BoxMon.NICKNAME_BYTES), Gen3BoxMon.NICKNAME_BYTES).copyInto(header, 0x08)
        header[0x12] = language.toByte()          // packed: language in the low 3 bits, no Mint above
        header[0x13] = FLAG_HAS_SPECIES.toByte()
        otName.copyOf(7).copyInto(header, 0x14)

        val d = ByteArray(48)
        // Growth
        putU16(d, 0, species)
        val exp = rules.expForLevel(species, level)
        if (packed) {
            // 21 bits of experience, the nickname's 11th letter above (0xFF: ten or fewer).
            val eleventh = if (name.length > 10) Gen3Names.encode(name.substring(10, 11), 1)[0].toLong() and 0xFF else 0xFFL
            putU32(d, 4, (exp and 0x1FFFFFL) or (eleventh shl 21))
        } else putU32(d, 4, exp)
        d[9] = FRIENDSHIP.toByte()
        when {
            packed -> putU16(d, 10, BALL_POKE)
            cfru -> d[10] = BALL_POKE.toByte()
        }
        // Attacks
        val moves = initialMoves(rules, species, level)
        moves.forEachIndexed { i, m ->
            putU16(d, 12 + i * 2, m)
            d[20 + i] = rules.basePp(m).toByte()
        }
        // Misc
        d[37] = MET_FATEFUL.toByte()
        val origins = level or (metGame shl 7) or (if (packed) 0 else BALL_POKE shl 11) or (if (otFemale) 1 shl 15 else 0)
        putU16(d, 38, origins)
        val twoAbilities = rules.abilities(species).take(2).distinct().size == 2
        val abilityNum = if (twoAbilities) (personality and 1L).toInt() else 0
        var ivWord = 0L
        for (i in 0 until 6) ivWord = ivWord or (random.nextInt(32).toLong() shl (i * 5))
        if (!packed && !cfru) ivWord = ivWord or (abilityNum.toLong() shl 31)
        putU32(d, 40, ivWord)
        // The fateful-encounter bit (Mew and Deoxys obey only with it); packed records keep the ability at 29-30.
        var ribbons = 1L shl 31
        if (packed) ribbons = ribbons or (abilityNum.toLong() shl 29)
        putU32(d, 44, ribbons)

        return Gen3BoxMon.fromParts(header, d, rules)
    }

    /** The species' name as the game names a new catch, in the letters a nickname can hold. */
    private fun nicknameOf(rules: Gen3Rules, species: Int): String {
        val raw = (rules.speciesName(species) ?: "").uppercase()
        val name = raw.filter { Gen3Names.encodable(it.toString()) }.trim()
        return name.ifEmpty { "POKéMON".filter { Gen3Names.encodable(it.toString()) } }.take(11)
    }

    /**
     * GiveBoxMonInitialMoveset: the last four moves it learns by level up to [level], oldest first. The rules give only
     * "what it could know at a level", so a move's level is the lowest at which it shows up there and not at level 0
     * (TM, tutor and pre-evolution moves are there at every level).
     */
    fun initialMoves(rules: Gen3Rules, species: Int, level: Int): List<Int> {
        if (species == SPECIES_SMEARGLE) return listOf(MOVE_SKETCH)
        val always = rules.learnable(species, 0)
        val byLevel = (rules.learnable(species, level) - always).map { move ->
            var lo = 1
            var hi = level
            while (lo < hi) {
                val mid = (lo + hi) / 2
                if (move in rules.learnable(species, mid)) hi = mid else lo = mid + 1
            }
            move to lo
        }.sortedWith(compareBy({ it.second }, { it.first }))
        val moves = byLevel.takeLast(4).map { it.first }
        if (moves.isNotEmpty()) return moves
        // A game whose learnsets didn't read: one move it may know, so the record is never moveless.
        return rules.learnable(species, level).filter { rules.basePp(it) > 0 }.sorted().take(1)
            .ifEmpty { throw SaveEditRefused(tr("No moves found for that Pokémon in this game")) }
    }

    /** GAME_VERSION for the met data: the base game of the save's family. */
    private fun metGame(e: Gen3SaveEditor): Int {
        val f = e.data.format
        return when {
            f.label.contains("Ruby", ignoreCase = true) -> 2
            f.kanto -> 4      // FireRed and its hacks
            else -> 3         // Emerald and its hacks
        }
    }

    /** The language of the save's own Pokémon (the party's first), else English. */
    private fun language(e: Gen3SaveEditor): Int =
        e.data.party.firstOrNull()?.mon?.language?.takeIf { it in 1..7 } ?: LANGUAGE_ENGLISH
}
