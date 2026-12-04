package com.pokedaisy.app.plugins

import com.pokedaisy.app.companion.data.save.BoxSlot
import com.pokedaisy.app.companion.data.save.MonSaveEditor

/**
 * PokeDaisy Plugins: ADD POKéMON. Puts a new Pokémon, caught by the save's own trainer, into an empty PC slot. It is then
 * an ordinary Pokémon of that save, so the save editor's own page changes its level, nature, shininess, IVs / EVs, moves,
 * item and nickname, each within the game's rules ([MonSaveEditor]).
 *
 * One creator per kind of save; the editor's working copy is changed and nothing is written until the editor's SAVE.
 */
interface MonCreator {
    /** Whether this creator makes Pokémon for [editor]'s save. */
    fun handles(editor: MonSaveEditor): Boolean

    /** The species [editor]'s game has, by id, in the order to offer them. */
    fun species(editor: MonSaveEditor): List<Int>

    /** [species]' name in [editor]'s game, for the pick-list. */
    fun speciesLabel(editor: MonSaveEditor, species: Int): String

    /**
     * A new [species] at [level] (1-100) in the empty slot [at]: the save's trainer as its OT, met at [level] in a fateful
     * encounter, a Poké Ball, the moves it would know at that level, random IVs and personality, and the Pokédex marked as
     * a catch does. Throws [com.pokedaisy.app.companion.data.save.SaveEditRefused] with the reason when the game can't hold it.
     */
    fun create(editor: MonSaveEditor, at: BoxSlot, species: Int, level: Int)
}

/** The plugins the save editor asks. A new creator (Gen 4, Gen 5) goes in [creators]. */
object SaveEditorPlugins {
    val creators: List<MonCreator> = listOf(Gen3MonCreator)

    fun creatorFor(editor: MonSaveEditor): MonCreator? = creators.firstOrNull { it.handles(editor) }
}
