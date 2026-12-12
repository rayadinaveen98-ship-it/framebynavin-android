package com.framebynavin.app.data

import android.content.Context

/**
 * Purge local workspace journals only for canonically reviewed deletion IDs.
 * The durable fence and all journal mutations share CreatorDataGate's epoch
 * lock. A partial purge is replayable; callers must not acknowledge the
 * canonical deletion intent until every scoped operation has succeeded.
 */
internal object ReviewedProjectDraftCleanup {
    private const val EDITOR = "creator_editor_drafts_v19"
    private const val STAGE = "creator_stage_drafts_cw3"
    private const val CRAFT = "creator_output_craft_drafts_cw4"
    private const val LEARNING = "creator_output_learning_drafts_ux051e"

    private fun primaryKey(key: String): String = when {
        key.startsWith("mutation:") -> key.removePrefix("mutation:")
        // Held records are emitted with a single, colon-free suffix (UUID,
        // nanoTime or conflict/owner UUID). Strip exactly that suffix.
        key.startsWith("held:") -> key.removePrefix("held:").substringBeforeLast(':', "")
        else -> key
    }

    internal fun ownsKey(store: String, key: String, id: String): Boolean {
        val primary = primaryKey(key)
        return when (store) {
            EDITOR -> primary in setOf("project:$id", "script:$id", "publish:$id")
            STAGE -> primary.startsWith("stage:${id.length}:$id:")
            CRAFT -> primary.startsWith("cw4:${id.length}:$id:")
            LEARNING -> primary.startsWith("learning:${id.length}:$id:")
            else -> false
        }
    }

    /** Only invoked by the canonical, owner-reviewed deletion replay. */
    internal fun purge(context: Context, ids: Set<String>) {
        val app = context.applicationContext
        CreatorDataGate.fenceReviewedDeletedDrafts(app, ids) {
            for (name in listOf(EDITOR, STAGE, CRAFT, LEARNING)) {
                val prefs = app.getSharedPreferences(name, Context.MODE_PRIVATE)
                val keys = prefs.all.keys.filter { key -> ids.any { ownsKey(name, key, it) } }
                if (keys.isEmpty()) continue
                val edit = prefs.edit()
                keys.forEach { edit.remove(it) }
                check(edit.commit()) { "Could not remove reviewed project drafts; cleanup remains pending" }
            }
        }
    }
}
